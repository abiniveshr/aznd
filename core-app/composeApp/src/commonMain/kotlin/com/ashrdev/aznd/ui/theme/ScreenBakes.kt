package com.ashrdev.aznd.ui.theme

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.toArgb
import com.ashrdev.aznd.platform.AppFiles
import com.ashrdev.aznd.platform.Fs
import com.ashrdev.aznd.platform.MainThread
import com.ashrdev.aznd.platform.SettingsFactory
import com.ashrdev.aznd.platform.WorkerPool
import com.ashrdev.aznd.platform.availableProcessors
import com.ashrdev.aznd.platform.imageBitmapFromRawPixels
import com.ashrdev.aznd.platform.isOutOfMemory
import com.ashrdev.aznd.platform.joinPath
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.platform.plainPaint
import com.ashrdev.aznd.platform.rawPixelBytes
import com.ashrdev.aznd.platform.release
import com.ashrdev.aznd.platform.sha1Hex
import com.ashrdev.aznd.platform.uptimeNanos
import com.ashrdev.aznd.platform.withLocalMatrix
import com.ashrdev.aznd.platform.zlibCompressFast
import com.ashrdev.aznd.platform.zlibInflate
import com.ashrdev.aznd.ui.dashboard.DashboardStore
import com.ashrdev.aznd.ui.settings.PatternMode
import com.ashrdev.aznd.ui.settings.PerformanceStore
import kotlin.concurrent.Volatile
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.roundToInt

/** A gradient layer inside a bake, with the number of the bake's (active) patterns that lie below it. */
object ScreenBakes {
    private const val DIR = "screen_bake"
    private const val EXT = ".bake"
    private const val TEMP = ".tmp"
    private const val SIZES = "sizes"
    private const val MAGIC = 0x42414B31
    private const val HEADER = 12
    private const val MAX_SIDE = 16384
    private const val MAX_BYTES = 256L * 1024 * 1024
    private const val MAX_FOLDER_BYTES = 96L * 1024 * 1024
    private const val STALE_TEMP_MS = 10L * 60 * 1000
    private const val MAX_SIZES = 8

    private class BakeKey(val size: BakeSize, val id: BakeId) {
        override fun equals(other: Any?): Boolean = other is BakeKey && other.size == size && other.id == id
        override fun hashCode(): Int = size.hashCode() * 31 + id.hashCode()
    }

    private class Pending {
        val waiters = ArrayList<CancellableContinuation<Unit>>()
    }

    @Volatile
    private var settingsFactory: SettingsFactory? = null

    @Volatile
    private var platform: BakePlatform? = null

    @Volatile
    private var dir: String? = null

    private val lock = SynchronizedObject()
    private val memory = HashMap<BakeKey, ImageBitmap>()
    private val inFlight = HashMap<BakeKey, Pending>()
    private val sizesLock = SynchronizedObject()
    private val version = mutableIntStateOf(0)

    private val sizeState = mutableStateOf<BakeSize?>(null)
    private val themeRequired = mutableStateOf<Set<BakeId>>(emptySet())
    private val owners = LinkedHashMap<Any, Set<BakeId>>()
    private val ownersLock = SynchronizedObject()
    private val requiredState = mutableStateOf<Set<BakeId>>(emptySet())

    private val executor = WorkerPool("screen-bake", max(1, availableProcessors() - 1))

    fun init(files: AppFiles, settings: SettingsFactory, platform: BakePlatform) {
        settingsFactory = settings
        this.platform = platform
        dir = joinPath(files.dataDir, DIR)
    }

    var size: BakeSize?
        get() = sizeState.value
        set(value) {
            sizeState.value = value
        }

    fun idOf(fill: ResolvedFill): BakeId? {
        val style = fill.style
        val active = style.activePatterns
        if (active.isEmpty()) return null
        // Gradient layers are baked in only when they and the patterns both span the screen; otherwise the fill is drawn live.
        val layers = ArrayList<BakeLayer>()
        var below = 0
        for (item in style.stack()) when (item) {
            is FillItem.Pat -> if (item.spec.isActive) below++
            is FillItem.Grad -> if (item.layer.isActive) layers += BakeLayer(item.layer, below)
        }
        val screen = style.gradientAnchor == FillAnchor.SCREEN && style.patternAnchor == FillAnchor.SCREEN
        if (layers.isNotEmpty() && !screen) return null
        if (style.base == FillBase.SOLID) return BakeId(active, fill.base.toArgb(), null, layers)
        if (screen) return BakeId(active, null, style.gradient, layers)
        return BakeId(active, null, null)
    }

    fun themeSets(settings: ThemeSettings, dark: Boolean): Set<BakeId> {
        if (settings.useDynamicColor && dynamicColorSupported) return emptySet()
        val palette = if (dark) settings.dark else settings.light
        val out = LinkedHashSet<BakeId>()
        for (element in ThemeColor.entries) {
            if (!element.fillable) continue
            idOf(palette.resolved(element))?.let { out += it }
        }
        return out
    }

    fun systemDark(): Boolean = platform?.systemDark() ?: false

    fun readyFor(settings: ThemeSettings): Boolean {
        if (PerformanceStore.patternMode != PatternMode.BAKED) return true
        val dark = when (settings.mode) {
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
            ThemeMode.SYSTEM -> systemDark()
        }
        val sets = themeSets(settings, dark)
        if (sets.isEmpty()) return true
        val s = size ?: return false
        version.intValue
        return synchronized(lock) { sets.all { memory.containsKey(BakeKey(s, it)) } }
    }

    fun setThemeRequired(sets: Set<BakeId>) {
        themeRequired.value = sets
        refreshRequired()
    }

    fun require(owner: Any, sets: Set<BakeId>) {
        synchronized(ownersLock) { owners[owner] = sets }
        refreshRequired()
    }

    fun release(owner: Any) {
        synchronized(ownersLock) { owners.remove(owner) }
        refreshRequired()
    }

    private fun refreshRequired() {
        val out = LinkedHashSet<BakeId>(themeRequired.value)
        synchronized(ownersLock) { for (v in owners.values) out += v }
        requiredState.value = out
    }

    val required: Set<BakeId> get() = requiredState.value

    internal fun isRequired(set: BakeId): Boolean = set in requiredState.value

    internal fun bakeFor(set: BakeId, size: BakeSize): ImageBitmap? {
        version.intValue
        return synchronized(lock) { memory[BakeKey(size, set)] }
    }

    fun missing(sets: Set<BakeId>, size: BakeSize): Set<BakeId> {
        version.intValue
        return synchronized(lock) { sets.filterTo(LinkedHashSet()) { !memory.containsKey(BakeKey(size, it)) } }
    }

    suspend fun ensure(sets: Set<BakeId>, size: BakeSize, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }) {
        val todo = missing(sets, size).toList()
        if (todo.isEmpty()) return
        val total = todo.size
        val done = SynchronizedObject()
        var count = 0
        coroutineScope {
            for (set in todo) {
                launch {
                    await(BakeKey(size, set))
                    val n = synchronized(done) { ++count }
                    onMain { onProgress(n, total) }
                }
            }
        }
    }

    private fun onMain(block: () -> Unit) {
        if (MainThread.isCurrent()) block() else MainThread.post { block() }
    }

    private suspend fun await(key: BakeKey) {
        suspendCancellableCoroutine<Unit> { cont ->
            var ready = false
            var begin = false
            var pending: Pending? = null
            synchronized(lock) {
                if (memory.containsKey(key)) {
                    ready = true
                } else {
                    val existing = inFlight[key]
                    if (existing != null) {
                        existing.waiters.add(cont)
                        pending = existing
                    } else {
                        val made = Pending()
                        made.waiters.add(cont)
                        inFlight[key] = made
                        pending = made
                        begin = true
                    }
                }
            }
            val p = pending
            if (ready || p == null) {
                cont.resume(Unit)
            } else {
                cont.invokeOnCancellation { synchronized(lock) { p.waiters.remove(cont) } }
                if (begin) {
                    try {
                        executor.execute { runBake(key, p) }
                    } catch (_: Throwable) {
                        finish(key, p, null, false)
                    }
                }
            }
        }
    }

    private fun runBake(key: BakeKey, pending: Pending) {
        var bitmap: ImageBitmap? = null
        var fresh = false
        try {
            bitmap = loadFile(key)
            if (bitmap == null) {
                bitmap = composite(key)
                fresh = true
            }
        } catch (_: Throwable) {
            bitmap = null
            fresh = false
        }
        finish(key, pending, bitmap, fresh)
    }

    private fun finish(key: BakeKey, pending: Pending, bitmap: ImageBitmap?, fresh: Boolean) {
        val waiters: List<CancellableContinuation<Unit>> = synchronized(lock) {
            if (bitmap != null) memory[key] = bitmap
            inFlight.remove(key)
            val taken = ArrayList(pending.waiters)
            pending.waiters.clear()
            taken
        }
        if (bitmap != null) version.intValue = version.intValue + 1
        for (w in waiters) {
            runCatching { if (w.isActive) w.resume(Unit) }
        }
        if (fresh && bitmap != null) runCatching { save(key, bitmap) }
    }

    fun prebake(sets: Set<BakeId>, size: BakeSize) {
        for (set in sets) {
            val key = BakeKey(size, set)
            try {
                executor.execute { runCatching { prebakeOne(key) } }
            } catch (_: Throwable) {
            }
        }
    }

    private fun prebakeOne(key: BakeKey) {
        val f = fileOf(key) ?: return
        if (Fs.isFile(f)) return
        val held = synchronized(lock) { if (inFlight.containsKey(key)) return else memory[key] }
        if (held != null) {
            save(key, held)
            return
        }
        val made = composite(key)
        try {
            save(key, made)
        } finally {
            made.release()
        }
    }

    fun retainOnly(sets: Set<BakeId>, size: BakeSize) {
        val changed = synchronized(lock) {
            val iter = memory.keys.iterator()
            var any = false
            while (iter.hasNext()) {
                val k = iter.next()
                if (k.size != size || k.id !in sets) {
                    iter.remove()
                    any = true
                }
            }
            any
        }
        if (changed) version.intValue = version.intValue + 1
    }

    private fun composite(key: BakeKey): ImageBitmap {
        val w = key.size.width
        val h = key.size.height
        val bitmap = ImageBitmap(w, h, ImageBitmapConfig.Argb8888)
        try {
            val canvas = Canvas(bitmap)
            val paint = plainPaint()
            paint.filterQuality = FilterQuality.Low
            val whole = Rect(0f, 0f, w.toFloat(), h.toFloat())
            val id = key.id
            id.solid?.let { canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), plainPaint(antiAlias = false).apply { color = Color(it) }) }
            id.gradient?.let { g ->
                paint.shader = FillRender.gradientShader(g, whole)
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
                paint.shader = null
            }
            fun drawLayers(slot: Int) {
                for (bl in id.layers) {
                    if (bl.slot != slot) continue
                    val lp = plainPaint()
                    lp.shader = FillRender.gradientShader(bl.layer.gradient, whole)
                    lp.color = alphaColor((bl.layer.opacity.coerceIn(0f, 1f) * 255f).roundToInt())
                    lp.blendMode = bl.layer.blend.bake()
                    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), lp)
                }
            }
            drawLayers(0)
            for ((pi, p) in id.patterns.withIndex()) {
                if (p.kind == PatternKind.NONE) continue
                for (layer in PatternMath.placed(p.kind, p.scale, key.size.density)) {
                    val tile = PatternTiles.tile(p.kind, p.tint, p.seed + layer.seedShift) ?: continue
                    var m = Affine.scale(layer.scaleX, layer.scaleY)
                    if (layer.rotate != 0f) m = m.postRotate(layer.rotate)
                    paint.shader = ImageShader(tile, TileMode.Repeated, TileMode.Repeated).withLocalMatrix(m.toMatrix())
                    paint.color = alphaColor(((p.intensity * layer.alpha).coerceIn(0f, 1f) * 255f).roundToInt())
                    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
                }
                paint.shader = null
                drawLayers(pi + 1)
            }
            // A layer on top of the last pattern is slot patterns.size; patterns that are NONE never counted.
            paint.shader = null
        } catch (t: Throwable) {
            bitmap.release()
            throw t
        }
        return bitmap
    }

    private fun canonical(id: BakeId, size: BakeSize): String =
        "v${PatternMath.GENERATOR_VERSION}|${size.width}x${size.height}|${size.density}|" + id.patterns.toJsonArray().toString() +
            "|" + (id.solid?.toString() ?: "-") + "|" + (id.gradient?.toJson()?.toString() ?: "-") +
            (if (id.layers.isEmpty()) "" else "|" + id.layers.joinToString(";") { it.slot.toString() + it.layer.toJson().toString() })

    private fun nameOf(id: BakeId, size: BakeSize): String = sha1Hex(canonical(id, size))

    private fun fileOf(key: BakeKey): String? {
        val d = dir ?: return null
        return joinPath(d, nameOf(key.id, key.size) + EXT)
    }

    private fun loadFile(key: BakeKey): ImageBitmap? {
        val f = fileOf(key) ?: return null
        if (!Fs.isFile(f)) return null
        val w = key.size.width
        val h = key.size.height
        val bytes = w.toLong() * h * 4L
        if (w <= 0 || h <= 0 || w > MAX_SIDE || h > MAX_SIDE || bytes > MAX_BYTES) return null
        return try {
            val file = Fs.readBytes(f)
            if (file == null || file.size < HEADER || readInt(file, 0) != MAGIC || readInt(file, 4) != w || readInt(file, 8) != h) {
                Fs.delete(f)
                null
            } else {
                val pixels = zlibInflate(file, HEADER, bytes.toInt())
                if (pixels == null) {
                    Fs.delete(f)
                    null
                } else {
                    val bitmap = imageBitmapFromRawPixels(w, h, pixels)
                    Fs.setLastModified(f, nowMillis())
                    bitmap
                }
            }
        } catch (e: Throwable) {
            if (isOutOfMemory(e)) throw e
            Fs.delete(f)
            null
        }
    }

    private fun readInt(b: ByteArray, at: Int): Int =
        ((b[at].toInt() and 0xFF) shl 24) or ((b[at + 1].toInt() and 0xFF) shl 16) or ((b[at + 2].toInt() and 0xFF) shl 8) or (b[at + 3].toInt() and 0xFF)

    private fun writeInt(b: ByteArray, at: Int, v: Int) {
        b[at] = (v ushr 24).toByte()
        b[at + 1] = (v ushr 16).toByte()
        b[at + 2] = (v ushr 8).toByte()
        b[at + 3] = v.toByte()
    }

    private fun save(key: BakeKey, bitmap: ImageBitmap) {
        if (PerformanceStore.patternMode != PatternMode.BAKED) return
        val d = dir ?: return
        val name = nameOf(key.id, key.size)
        val temp = joinPath(d, "$name.${uptimeNanos()}$TEMP")
        try {
            Fs.mkdirs(d)
            val packed = zlibCompressFast(bitmap.rawPixelBytes())
            val out = ByteArray(HEADER + packed.size)
            writeInt(out, 0, MAGIC)
            writeInt(out, 4, bitmap.width)
            writeInt(out, 8, bitmap.height)
            packed.copyInto(out, HEADER)
            if (!Fs.writeBytes(temp, out)) {
                Fs.delete(temp)
                return
            }
            if (Fs.rename(temp, joinPath(d, name + EXT))) recordSize(d, key.size) else Fs.delete(temp)
        } catch (_: Throwable) {
            Fs.delete(temp)
        }
    }

    private fun readSizes(d: String): List<BakeSize> {
        val f = joinPath(d, SIZES)
        if (!Fs.isFile(f)) return emptyList()
        val out = ArrayList<BakeSize>()
        runCatching {
            for (line in (Fs.readBytes(f) ?: return emptyList()).decodeToString().lines()) {
                val parts = line.trim().split(' ')
                if (parts.size != 3) continue
                val w = parts[0].toIntOrNull() ?: continue
                val h = parts[1].toIntOrNull() ?: continue
                val dens = parts[2].toFloatOrNull() ?: continue
                out += BakeSize(w, h, dens)
            }
        }
        return out
    }

    private fun recordSize(d: String, size: BakeSize) {
        synchronized(sizesLock) {
            runCatching {
                val all = ArrayList(readSizes(d))
                all.remove(size)
                all.add(size)
                val kept = all.takeLast(MAX_SIZES)
                Fs.writeBytes(joinPath(d, SIZES), kept.joinToString("\n") { "${it.width} ${it.height} ${it.density}" }.encodeToByteArray())
            }
        }
    }

    fun clearAll() {
        val d = dir
        synchronized(lock) { memory.clear() }
        version.intValue = version.intValue + 1
        if (d == null) return
        try {
            executor.execute { runCatching { Fs.deleteRecursively(d) } }
        } catch (_: Throwable) {
        }
    }

    fun storedBytes(): Long {
        val d = dir ?: return 0L
        return Fs.totalBytes(d)
    }

    fun sweepAsync(settings: ThemeSettings) {
        val settingsFactory = settingsFactory ?: return
        try {
            executor.execute { runCatching { sweep(settingsFactory, settings) } }
        } catch (_: Throwable) {
        }
    }

    private fun appCardArgb(settings: ThemeSettings, dark: Boolean): Int {
        if (settings.useDynamicColor && dynamicColorSupported) {
            platform?.dynamicCardArgb(dark)?.let { return it }
        }
        val palette = if (dark) settings.dark else settings.light
        return palette.resolved(ThemeColor.CARD).representative().toArgb()
    }

    private fun sweep(settingsFactory: SettingsFactory, settings: ThemeSettings) {
        val d = dir ?: return
        val files = Fs.list(d) ?: return
        val now = nowMillis()
        val bakes = ArrayList<String>()
        for (n in files) {
            if (n.endsWith(TEMP)) {
                if (now - Fs.lastModified(joinPath(d, n)) > STALE_TEMP_MS) Fs.delete(joinPath(d, n))
            } else if (n.endsWith(EXT)) {
                bakes += n
            }
        }
        val look = runCatching { DashboardStore(settingsFactory).look }.getOrNull() ?: return
        val keepSets = LinkedHashSet<BakeId>()
        keepSets += themeSets(settings, false)
        keepSets += themeSets(settings, true)
        idOf(ResolvedFill(Color(look.bgA), look.backgroundFill()))?.let { keepSets += it }
        val panels = LinkedHashSet<Int>()
        if (look.customColors) {
            panels += look.tileColor
        } else {
            panels += appCardArgb(settings, false)
            panels += appCardArgb(settings, true)
        }
        for (panel in panels) idOf(ResolvedFill(Color(panel), look.tileFill))?.let { keepSets += it }
        val current = size
        val sizes = LinkedHashSet<BakeSize>(readSizes(d))
        if (current != null) sizes += current
        val keep = HashSet<String>()
        for (s in sizes) for (set in keepSets) keep += nameOf(set, s) + EXT
        val currentNames = HashSet<String>()
        if (current != null) for (set in keepSets) currentNames += nameOf(set, current) + EXT
        val kept = ArrayList<String>()
        var total = 0L
        for (n in bakes) {
            if (n in keep) {
                kept += n
                total += Fs.length(joinPath(d, n))
            } else {
                Fs.delete(joinPath(d, n))
            }
        }
        if (total <= MAX_FOLDER_BYTES) return
        val candidates = kept.filter { it !in currentNames }.sortedBy { Fs.lastModified(joinPath(d, it)) }
        for (n in candidates) {
            if (total <= MAX_FOLDER_BYTES) break
            val len = Fs.length(joinPath(d, n))
            if (Fs.delete(joinPath(d, n))) total -= len
        }
    }
}
