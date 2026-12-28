package com.ashrdev.aznd.ui.body3d

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import com.ashrdev.aznd.domain.workout.Muscle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan
import kotlin.time.TimeSource

/** Draws a list of independent triangles, three vertices (x, y) each, with one ARGB colour per vertex. One native call. */
expect fun DrawScope.drawTriangleList(positions: FloatArray, colors: IntArray, vertexCount: Int)

/** Draws [floatCount] / 4 line segments (x0, y0, x1, y1 ...) in one colour. One native call. */
expect fun DrawScope.drawLineList(points: FloatArray, floatCount: Int, argb: Int, strokeWidth: Float)

/** The per-part line settings of the line and hologram looks; [kind] is one of the LINES_* constants. */
internal class LineLook(
    val kind: IntArray,
    val strength: FloatArray,
    val classOf: IntArray,
    val classArgb: IntArray,
    val classThick: BooleanArray
)

/** A [BodyStyle] worked out per part of one asset. */
class ResolvedBodyStyle internal constructor(
    internal val fill: BooleanArray,
    internal val edges: BooleanArray,
    internal val rgb: IntArray,
    internal val alpha: FloatArray,
    internal val batchArgb: IntArray,
    internal val batchParts: Array<IntArray>,
    internal val look: LineLook? = null,
    internal val hologram: Boolean = false,
    internal val dark: Boolean = true,
    /** For the looks without fills: the same parts filled invisibly, built only when a tap has to find a part. */
    internal val pickable: ResolvedBodyStyle? = null
)

/**
 * Software renderer for the body: projects the deformed vertices, lights them, depth-sorts every drawn
 * triangle back to front (counting sort) and hands the result to the canvas as one triangle list. The buffers
 * are allocated once, so a frame allocates nothing. Not thread-safe: build, draw and pick on the UI thread.
 */
class BodyRenderer(private val asset: BodyAsset) {
    private val vertexCount = asset.vertexCount
    private val triCount = asset.triCount
    private val parts = asset.parts

    private val sx = FloatArray(vertexCount)
    private val sy = FloatArray(vertexCount)
    private val depth = FloatArray(vertexCount)
    private val colFront = IntArray(vertexCount)
    private val colBack = IntArray(vertexCount)
    private val triFront = BooleanArray(triCount)
    private val visTris = IntArray(triCount)
    private val bucketOf = IntArray(triCount)
    private val sorted = IntArray(triCount)
    private val counts = IntArray(BUCKETS + 1)
    private val outPos = FloatArray(triCount * 6)
    private val outCol = IntArray(triCount * 3)
    private var edgePts = FloatArray(0)

    private var emitted = 0
    private var lastBody: DeformedBody? = null
    private var lastYaw = 0f
    private var lastPitch = 0f
    private var lastZoom = 1f
    private var lastFocus = 0.5f
    private var lastPan = 0f
    private var lastWidth = 0f
    private var lastHeight = 0f
    private var lastResolved: ResolvedBodyStyle? = null

    /** Number of triangles drawn by the last [render]. */
    val drawnTriangles: Int get() = emitted

    /** Milliseconds the last [render] spent projecting, lighting and sorting (without the canvas call). */
    var lastBuildMs: Float = 0f
        private set

    private var outTex = FloatArray(0)
    private var uvPx = FloatArray(0)
    private var uvPxW = 0
    private var uvPxH = 0

    fun resolve(style: BodyStyle): ResolvedBodyStyle {
        val look = style.mode ?: BodyRenderMode.SOLID
        if (look.isLinework) return resolveLinework(style, look)
        val n = parts.size
        val fill = BooleanArray(n)
        val edges = BooleanArray(n)
        val rgb = IntArray(n)
        val alpha = FloatArray(n)
        val edgeColor = IntArray(n)
        for ((i, part) in parts.withIndex()) {
            val info = part.info
            if ((info.isBone || info.withBones) && !style.showBones) continue
            val byPart = style.byPart[info.name] ?: style.byPart[BodyParts.baseName(info.name)]
            val styled: PartStyle?
            val ps: PartStyle
            if (info.isBone) {
                styled = byPart ?: style.bone
                ps = styled
            } else {
                styled = byPart
                    ?: info.muscle?.let { style.byMuscle[it] }
                    ?: info.group?.let { style.byGroup[it] }
                ps = styled ?: style.muscleBase
            }
            if (!ps.visible) continue
            var a = ps.alpha * ps.color.alpha
            val wire = ps.wireframe
            when (look) {
                BodyRenderMode.SOLID, BodyRenderMode.TEXTURED -> {
                    fill[i] = !wire
                    edges[i] = wire
                }
                BodyRenderMode.XRAY -> {
                    if (styled == null) a = GHOST_ALPHA
                    fill[i] = !wire
                    edges[i] = wire
                }
                BodyRenderMode.WIREFRAME -> {
                    fill[i] = styled != null && !wire
                    edges[i] = true
                }
                else -> {}
            }
            rgb[i] = ps.color.toArgb() and 0xFFFFFF
            alpha[i] = a.coerceIn(0f, 1f)
            if (edges[i]) {
                val ea = if (look == BodyRenderMode.WIREFRAME) {
                    if (styled == null) 0.55f else max(a, 0.6f)
                } else a
                val base = if (fill[i]) Color(scale(rgb[i], 0.55f) or (0xFF shl 24)) else Color(rgb[i] or (0xFF shl 24))
                edgeColor[i] = base.copy(alpha = ea.coerceIn(0f, 1f)).toArgb()
            }
        }
        val batchIds = LinkedHashMap<Int, MutableList<Int>>()
        for (i in 0 until n) if (edges[i]) batchIds.getOrPut(edgeColor[i]) { ArrayList() }.add(i)
        val argb = IntArray(batchIds.size)
        val batchParts = Array(batchIds.size) { IntArray(0) }
        var b = 0
        for ((color, list) in batchIds) {
            argb[b] = color
            batchParts[b] = list.toIntArray()
            b++
        }
        return ResolvedBodyStyle(fill, edges, rgb, alpha, argb, batchParts)
    }

    private fun resolveLinework(style: BodyStyle, mode: BodyRenderMode): ResolvedBodyStyle {
        val n = parts.size
        val fill = BooleanArray(n)
        val edges = BooleanArray(n)
        val rgb = IntArray(n)
        val alpha = FloatArray(n)
        val kind = IntArray(n)
        val strength = FloatArray(n)
        val classOf = IntArray(n)
        val classes = LinkedHashMap<Int, Int>()
        val styledCount = style.byMuscle.size + style.byGroup.size + style.byPart.size
        val selective = styledCount in 1 until Muscle.values().size
        val lineKind = when (mode) {
            BodyRenderMode.FIBRE_LINES -> LINES_FIBRE
            else -> LINES_SILHOUETTE
        }
        for ((i, part) in parts.withIndex()) {
            val info = part.info
            if ((info.isBone || info.withBones) && !style.showBones) continue
            val byPart = style.byPart[info.name] ?: style.byPart[BodyParts.baseName(info.name)]
            val color: Color
            var s: Float
            var thick = false
            if (info.isBone) {
                val ps = byPart ?: style.bone
                if (!ps.visible) continue
                color = ps.color
                s = BONE_STRENGTH * ps.alpha
            } else {
                val styled = byPart
                    ?: info.muscle?.let { style.byMuscle[it] }
                    ?: info.group?.let { style.byGroup[it] }
                if (styled != null) {
                    if (!styled.visible) continue
                    color = styled.color
                    s = styled.alpha * styled.color.alpha
                    thick = selective
                } else {
                    val tint = info.tint?.let { style.groupTint[it] } ?: style.deepTint
                    color = if (tint == Color.Unspecified) style.muscleBase.color else tint
                    s = when {
                        info.muscle == null -> DEEP_STRENGTH
                        styledCount > 0 -> BACKGROUND_STRENGTH
                        else -> PLAIN_STRENGTH
                    }
                }
            }
            val argb = color.toArgb() and 0xFFFFFF
            rgb[i] = argb
            edges[i] = true
            kind[i] = lineKind
            strength[i] = s.coerceIn(0f, 1f)
            classOf[i] = classes.getOrPut(argb or (if (thick) 1 shl 24 else 0)) { classes.size }
            if (mode == BodyRenderMode.HOLOGRAM) {
                fill[i] = true
                alpha[i] = (HOLO_BASE_ALPHA * (0.5f + strength[i])).coerceIn(0.05f, 0.9f)
            } else {
                alpha[i] = PICK_ALPHA
            }
        }
        val classArgb = IntArray(classes.size)
        val classThick = BooleanArray(classes.size)
        for ((key, c) in classes) {
            classArgb[c] = (key and 0xFFFFFF) or (0xFF shl 24)
            classThick[c] = key and (1 shl 24) != 0
        }
        val look = LineLook(kind, strength, classOf, classArgb, classThick)
        val holo = mode == BodyRenderMode.HOLOGRAM
        val pickable = if (holo) null else ResolvedBodyStyle(
            edges.copyOf(), edges, rgb, alpha, IntArray(0), emptyArray()
        )
        return ResolvedBodyStyle(fill, edges, rgb, alpha, IntArray(0), emptyArray(), look, holo, style.dark, pickable)
    }

    /**
     * Projects and draws [body] on this scope. [yaw] and [pitch] are degrees (yaw 0 looks at the front,
     * positive pitch looks from above); [zoom] 1 fits the whole body into the view. With [shading] (and a
     * model that has texture coordinates) the lighting comes from the normal map instead of the vertex normals.
     */
    fun DrawScope.render(
        body: DeformedBody,
        style: ResolvedBodyStyle,
        yaw: Float,
        pitch: Float,
        zoom: Float,
        shading: NormalMapShading? = null,
        pixelScale: Float = 1f,
        focus: Float = 0.5f,
        pan: Float = 0f
    ) {
        lastFocus = focus
        lastPan = pan
        if (body.asset !== asset) return
        val shaded = if (shading != null && style.look == null && asset.uv != null && normalMapShadingSupported()) shading else null
        val started = TimeSource.Monotonic.markNow()
        val m = build(body, style, yaw, pitch, zoom, size.width, size.height, shaded)
        lastBuildMs = started.elapsedNow().inWholeMicroseconds / 1000f
        if (shaded != null) setRotation(shaded.rotation, yaw, pitch)
        if (m > 0) {
            if (shaded != null) {
                drawShadedTriangleList(outPos, outCol, outTex, m * 3, shaded)
            } else {
                drawTriangleList(outPos, outCol, m * 3)
            }
        }
        val stroke = max(1f, density * 0.75f)
        if (style.look != null) {
            drawLooks(style, max(1f, density * pixelScale))
            return
        }
        val e = asset.edges
        for (batch in style.batchParts.indices) {
            var k = 0
            if (edgePts.size < e.count * 4) edgePts = FloatArray(e.count * 4)
            for (p in style.batchParts[batch]) {
                for (i in e.partStart[p] until e.partStart[p + 1]) {
                    val t1 = e.t1[i]
                    if (!triFront[e.t0[i]] && (t1 < 0 || !triFront[t1])) continue
                    edgePts[k] = sx[e.a[i]]
                    edgePts[k + 1] = sy[e.a[i]]
                    edgePts[k + 2] = sx[e.b[i]]
                    edgePts[k + 3] = sy[e.b[i]]
                    k += 4
                }
            }
            if (k > 0) drawLineList(edgePts, k, style.batchArgb[batch], stroke)
        }
    }

    /** Silhouette edges or fibre segments of the line looks, grouped by colour class and opacity, drawn one call per group. */
    private fun DrawScope.drawLooks(style: ResolvedBodyStyle, stroke: Float) {
        val look = style.look ?: return
        val classes = look.classArgb.size
        val buckets = classes * ALPHA_LEVELS
        if (lineCounts.size < buckets + 1) lineCounts = IntArray(buckets + 1)
        lineCounts.fill(0, 0, buckets + 1)
        collectLines(style, look, null)
        var total = 0
        for (b in 0 until buckets) {
            val c = lineCounts[b + 1]
            lineCounts[b + 1] = total
            total += c
        }
        if (total == 0) return
        if (edgePts.size < total * 4) edgePts = FloatArray(total * 4)
        collectLines(style, look, edgePts)
        // lineCounts[b + 1] is now the end of bucket b
        for (b in 0 until buckets) {
            val from = if (b == 0) 0 else lineCounts[b]
            val to = lineCounts[b + 1]
            if (to <= from) continue
            val cls = b / ALPHA_LEVELS
            val a = ((b % ALPHA_LEVELS) + 0.5f) / ALPHA_LEVELS
            val argb = (look.classArgb[cls] and 0xFFFFFF) or ((a * 255f + 0.5f).toInt().coerceIn(0, 255) shl 24)
            drawLineListFrom(edgePts, from * 4, (to - from) * 4, argb, if (look.classThick[cls]) stroke * THICK else stroke)
        }
    }

    private fun DrawScope.drawLineListFrom(points: FloatArray, offset: Int, floatCount: Int, argb: Int, stroke: Float) {
        if (offset != 0) points.copyInto(points, 0, offset, offset + floatCount)
        drawLineList(points, floatCount, argb, stroke)
    }

    private var lineCounts = IntArray(0)

    /**
     * One pass over the lines of the current frame. With [out] null it only counts them per bucket
     * (into lineCounts[bucket + 1]); otherwise it writes them at the running offsets, which advance by one line a write.
     */
    private fun collectLines(style: ResolvedBodyStyle, look: LineLook, out: FloatArray?) {
        val e = asset.edges
        val near = viewNear
        val fade = FAR_FADE / (viewFar - viewNear).coerceAtLeast(1e-4f)
        val fibres = if (look.kind.any { it == LINES_FIBRE }) asset.fibres else null
        for (p in parts.indices) {
            val kind = look.kind[p]
            if (kind == 0) continue
            val strength = look.strength[p]
            val cls = look.classOf[p] * ALPHA_LEVELS
            val silMult = if (kind == LINES_FIBRE) FIBRE_SILHOUETTE else HOLO_SILHOUETTE
            for (i in e.partStart[p] until e.partStart[p + 1]) {
                val front0 = triFront[e.t0[i]]
                val t1 = e.t1[i]
                val front1 = t1 >= 0 && triFront[t1]
                if (front0 == front1) continue
                val a = e.a[i]
                val b = e.b[i]
                val d = (depth[a] + depth[b]) * 0.5f
                put(out, cls, strength * silMult * (1f - (d - near) * fade), sx[a], sy[a], sx[b], sy[b])
            }
            if (kind == LINES_FIBRE && fibres != null) {
                for (i in fibres.partStart[p] until fibres.partStart[p + 1]) {
                    if (!triFront[fibres.tri[i]]) continue
                    val a = fibres.a[i]
                    val b = fibres.b[i]
                    val c = fibres.c[i]
                    val d = fibres.d[i]
                    val s0 = fibres.sa[i]
                    val s1 = fibres.sc[i]
                    val dep = (depth[a] + depth[b] + depth[c] + depth[d]) * 0.25f
                    put(
                        out, cls, strength * FIBRE_MULT * (1f - (dep - near) * fade),
                        sx[a] + (sx[b] - sx[a]) * s0, sy[a] + (sy[b] - sy[a]) * s0,
                        sx[c] + (sx[d] - sx[c]) * s1, sy[c] + (sy[d] - sy[c]) * s1
                    )
                }
            }
        }
    }

    private fun put(out: FloatArray?, cls: Int, alpha: Float, x0: Float, y0: Float, x1: Float, y1: Float) {
        if (alpha < MIN_LINE_ALPHA) return
        val bucket = cls + min(ALPHA_LEVELS - 1, (alpha * ALPHA_LEVELS).toInt())
        if (out == null) {
            lineCounts[bucket + 1]++
        } else {
            val at = lineCounts[bucket + 1]++ * 4
            out[at] = x0
            out[at + 1] = y0
            out[at + 2] = x1
            out[at + 3] = y1
        }
    }

    private var viewNear = 0f
    private var viewFar = 1f

    /** Fills the vertex and triangle buffers for one frame; returns the number of triangles to draw. */
    internal fun build(
        body: DeformedBody,
        style: ResolvedBodyStyle,
        yaw: Float,
        pitch: Float,
        zoom: Float,
        width: Float,
        height: Float,
        shading: NormalMapShading? = null
    ): Int {
        lastResolved = style
        lastBody = body
        lastYaw = yaw
        lastPitch = pitch
        lastZoom = zoom
        lastWidth = width
        lastHeight = height
        emitted = 0
        if (width < 1f || height < 1f) return 0
        val bb = body.bbox
        val bodyH = bb[5] - bb[2]
        val bodyW = max(bb[3] - bb[0], bb[4] - bb[1])
        val tanHalf = tan(FOV_DEG * 0.5 * PI / 180.0).toFloat()
        val visibleH = max(bodyH * FIT_PAD, bodyW * FIT_PAD * height / width) / zoom.coerceAtLeast(0.05f)
        val dist = visibleH * 0.5f / tanHalf
        val focal = height * 0.5f / tanHalf
        val yr = yaw * (PI / 180.0).toFloat()
        val cx = (bb[0] + bb[3]) * 0.5f + cos(yr) * lastPan * bodyH
        val cy = (bb[1] + bb[4]) * 0.5f - sin(yr) * lastPan * bodyH
        val cz = bb[2] + (bb[5] - bb[2]) * lastFocus
        val pr = pitch * (PI / 180.0).toFloat()
        val cyaw = cos(yr)
        val syaw = sin(yr)
        val cp = cos(pr)
        val sp = sin(pr)
        val halfW = width * 0.5f
        val halfH = height * 0.5f

        val pos = body.positions
        val nrm = body.normals
        val shaded = shading != null && asset.uv != null
        if (shaded) shading!!.selectLevel(height * bodyH / visibleH)
        var nearD = Float.MAX_VALUE
        var farD = -Float.MAX_VALUE
        val holo = style.hologram
        for ((i, part) in parts.withIndex()) {
            if (!style.fill[i] && !style.edges[i]) continue
            val a = style.alpha[i]
            val rgb = style.rgb[i]
            val alphaBits = (a * 255f + 0.5f).toInt().coerceIn(0, 255) shl 24
            val r = (rgb shr 16) and 0xFF
            val g = (rgb shr 8) and 0xFF
            val bl = rgb and 0xFF
            var depthSum = 0f
            for (v in part.vertexStart until part.vertexStart + part.vertexCount) {
                val x = pos[v * 3] - cx
                val y = pos[v * 3 + 1] - cy
                val z = pos[v * 3 + 2] - cz
                val x1 = x * cyaw - y * syaw
                val y1 = x * syaw + y * cyaw
                val vy0 = z
                val vz0 = -y1
                val vy = vy0 * cp - vz0 * sp
                val vz = vz0 * cp + vy0 * sp
                val d = max(dist - vz, 0.05f)
                sx[v] = halfW + focal * x1 / d
                sy[v] = halfH - focal * vy / d
                depth[v] = d
                if (d < nearD) nearD = d
                if (d > farD) farD = d
                depthSum += d
                if (shaded) {
                    colFront[v] = alphaBits or rgb
                    continue
                }

                val nx = nrm[v * 3]
                val ny = nrm[v * 3 + 1]
                val nz = nrm[v * 3 + 2]
                val nx1 = nx * cyaw - ny * syaw
                val ny1 = nx * syaw + ny * cyaw
                val nvy0 = nz
                val nvz0 = -ny1
                val nvy = nvy0 * cp - nvz0 * sp
                val nvz = nvz0 * cp + nvy0 * sp
                if (holo) {
                    val rim = 1f - min(1f, abs(nvz))
                    val glow = rim * rim
                    val va = (a * (HOLO_CORE + (1f - HOLO_CORE) * glow)).coerceIn(0f, 1f)
                    val c = if (style.dark) {
                        pack(
                            (r + (255 - r) * HOLO_GLOW * glow).toInt(), (g + (255 - g) * HOLO_GLOW * glow).toInt(),
                            (bl + (255 - bl) * HOLO_GLOW * glow).toInt(), 1f
                        )
                    } else {
                        pack(r, g, bl, 1f - HOLO_DARKEN * glow)
                    }
                    colFront[v] = ((va * 255f + 0.5f).toInt() shl 24) or c
                    colBack[v] = colFront[v]
                    continue
                }
                val lit = light(nx1, nvy, nvz)
                colFront[v] = alphaBits or pack(r, g, bl, lit)
                colBack[v] = alphaBits or pack(r, g, bl, BodyLighting.BACK_LIT)
            }
            partDepth[i] = depthSum / part.vertexCount.coerceAtLeast(1)
        }

        if (nearD <= farD) {
            viewNear = nearD
            viewFar = farD
        }
        if (shaded) prepareTexCoords(shading!!)

        val idx = asset.indices
        var m = 0
        var minD = Float.MAX_VALUE
        var maxD = -Float.MAX_VALUE
        for ((i, part) in parts.withIndex()) {
            val fills = style.fill[i]
            if (!fills && !style.edges[i]) continue
            val opaque = style.alpha[i] >= 1f
            for (t in part.triStart until part.triStart + part.triCount) {
                val i0 = idx[t * 3]
                val i1 = idx[t * 3 + 1]
                val i2 = idx[t * 3 + 2]
                val area = (sx[i1] - sx[i0]) * (sy[i2] - sy[i0]) - (sx[i2] - sx[i0]) * (sy[i1] - sy[i0])
                val front = area < 0f
                triFront[t] = front
                if (!fills || area == 0f || (!front && opaque)) continue
                val own = if (sortFarthest) max(depth[i0], max(depth[i1], depth[i2])) else (depth[i0] + depth[i1] + depth[i2]) * (1f / 3f)
                val d = own + (partDepth[i] - own) * sortBlend
                if (d < minD) minD = d
                if (d > maxD) maxD = d
                visTris[m] = t
                depth3[m] = d
                triDepth[t] = d
                m++
            }
        }
        if (m == 0) return 0

        val span = (maxD - minD).coerceAtLeast(1e-6f)
        val scale = (BUCKETS - 1) / span
        counts.fill(0)
        for (k in 0 until m) {
            val bucket = ((maxD - depth3[k]) * scale).toInt().coerceIn(0, BUCKETS - 1)
            bucketOf[k] = bucket
            counts[bucket + 1]++
        }
        for (b in 0 until BUCKETS) counts[b + 1] += counts[b]
        for (k in 0 until m) sorted[counts[bucketOf[k]]++] = visTris[k]

        for (r in 0 until m) {
            val t = sorted[r]
            val i0 = idx[t * 3]
            val i1 = idx[t * 3 + 1]
            val i2 = idx[t * 3 + 2]
            val p = r * 6
            outPos[p] = sx[i0]
            outPos[p + 1] = sy[i0]
            outPos[p + 2] = sx[i1]
            outPos[p + 3] = sy[i1]
            outPos[p + 4] = sx[i2]
            outPos[p + 5] = sy[i2]
            val back = !shaded && !triFront[t]
            val c = if (back) colBack else colFront
            outCol[r * 3] = c[i0]
            outCol[r * 3 + 1] = c[i1]
            outCol[r * 3 + 2] = c[i2]
            if (shaded) {
                val q = r * 6
                outTex[q] = uvPx[i0 * 2]
                outTex[q + 1] = uvPx[i0 * 2 + 1]
                outTex[q + 2] = uvPx[i1 * 2]
                outTex[q + 3] = uvPx[i1 * 2 + 1]
                outTex[q + 4] = uvPx[i2 * 2]
                outTex[q + 5] = uvPx[i2 * 2 + 1]
            }
        }
        emitted = m
        return m
    }

    private val depth3 = FloatArray(triCount)
    private val triDepth = FloatArray(triCount)
    private val partDepth = FloatArray(parts.size)

    /** How much of a triangle's sort depth comes from the mean depth of its whole part (0 = the triangle alone). Tuned in the harness. */
    internal var sortBlend = 0.75f

    /** Sort by the farthest vertex instead of the centroid. */
    internal var sortFarthest = false

    /** The part under the point ([x], [y]) in the pixels of the last frame, front-most first; null for empty space. */
    fun pick(x: Float, y: Float): BodyPartInfo? = pickAll(x, y).firstOrNull()

    /**
     * Every part whose front surface lies under the point ([x], [y]) in the pixels of the last frame, front-most first,
     * within [PICK_DEPTH] metres of the first one and at most [PICK_MAX] of them. Two parts of the same muscle count once.
     */
    fun pickAll(x: Float, y: Float): List<BodyPartInfo> {
        var style = lastResolved ?: return emptyList()
        val pickable = style.pickable
        if (pickable != null) {
            val b = lastBody ?: return emptyList()
            build(b, pickable, lastYaw, lastPitch, lastZoom, lastWidth, lastHeight)
            style = pickable
        }
        val found = ArrayList<BodyPartInfo>()
        val seen = HashSet<Any>()
        var firstDepth = 0f
        for (r in emitted - 1 downTo 0) {
            val t = sorted[r]
            if (!triFront[t]) continue
            val part = asset.partOfTri[t].toInt()
            if (style.alpha[part] < PICK_MIN_ALPHA) continue
            val p = r * 6
            if (!inside(x, y, outPos[p], outPos[p + 1], outPos[p + 2], outPos[p + 3], outPos[p + 4], outPos[p + 5])) continue
            val info = parts[part].info
            if (found.isEmpty()) firstDepth = triDepth[t] else if (triDepth[t] - firstDepth > PICK_DEPTH) break
            if (!seen.add(info.muscle?.let { it to info.side } ?: info.name)) continue
            found.add(info)
            if (found.size >= PICK_MAX) break
        }
        return found
    }

    private fun inside(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float): Boolean {
        val d1 = (px - bx) * (ay - by) - (ax - bx) * (py - by)
        val d2 = (px - cx) * (by - cy) - (bx - cx) * (py - cy)
        val d3 = (px - ax) * (cy - ay) - (cx - ax) * (py - ay)
        val neg = d1 < 0f || d2 < 0f || d3 < 0f
        val pos = d1 > 0f || d2 > 0f || d3 > 0f
        return !(neg && pos)
    }

    private fun light(nx: Float, ny: Float, nz: Float): Float = BodyLighting.light(nx, ny, nz)

    /** Object space to view space, row-major: the same rotation [build] applies to the vertices. */
    private fun setRotation(m: FloatArray, yaw: Float, pitch: Float) {
        val yr = yaw * (PI / 180.0).toFloat()
        val pr = pitch * (PI / 180.0).toFloat()
        val cyaw = cos(yr)
        val syaw = sin(yr)
        val cp = cos(pr)
        val sp = sin(pr)
        m[0] = cyaw; m[1] = -syaw; m[2] = 0f
        m[3] = sp * syaw; m[4] = sp * cyaw; m[5] = cp
        m[6] = -cp * syaw; m[7] = -cp * cyaw; m[8] = sp
    }

    private fun prepareTexCoords(shading: NormalMapShading) {
        val uv = asset.uv ?: return
        val w = shading.map.width
        val h = shading.map.height
        if (uvPx.size != uv.size || uvPxW != w || uvPxH != h) {
            if (uvPx.size != uv.size) uvPx = FloatArray(uv.size)
            for (i in 0 until uv.size / 2) {
                uvPx[i * 2] = uv[i * 2] * w
                uvPx[i * 2 + 1] = (1f - uv[i * 2 + 1]) * h
            }
            uvPxW = w
            uvPxH = h
        }
        if (outTex.size != triCount * 6) outTex = FloatArray(triCount * 6)
    }

    private fun pack(r: Int, g: Int, b: Int, lit: Float): Int {
        val rr = min(255, (r * lit).toInt())
        val gg = min(255, (g * lit).toInt())
        val bb = min(255, (b * lit).toInt())
        return (rr shl 16) or (gg shl 8) or bb
    }

    private fun scale(rgb: Int, f: Float): Int {
        val r = (((rgb shr 16) and 0xFF) * f).toInt()
        val g = (((rgb shr 8) and 0xFF) * f).toInt()
        val b = ((rgb and 0xFF) * f).toInt()
        return (r shl 16) or (g shl 8) or b
    }

    private companion object {
        const val FOV_DEG = 30.0
        const val FIT_PAD = 1.12f
        const val BUCKETS = 16384
        const val GHOST_ALPHA = 0.10f
        const val PICK_MIN_ALPHA = 0.15f
        const val PICK_ALPHA = 0.5f
        const val PICK_DEPTH = 0.06f
        const val PICK_MAX = 8
        const val ALPHA_LEVELS = 6
        const val MIN_LINE_ALPHA = 0.06f
        const val FAR_FADE = 0.7f
        const val THICK = 1.7f
        const val FIBRE_MULT = 0.8f
        const val FIBRE_SILHOUETTE = 0.45f
        const val HOLO_SILHOUETTE = 0.8f
        const val BONE_STRENGTH = 0.5f
        const val DEEP_STRENGTH = 0.42f
        const val BACKGROUND_STRENGTH = 0.4f
        const val PLAIN_STRENGTH = 0.9f
        const val HOLO_BASE_ALPHA = 0.3f
        const val HOLO_CORE = 0.25f
        const val HOLO_GLOW = 0.6f
        const val HOLO_DARKEN = 0.4f
        const val LINES_FIBRE = 2
        const val LINES_SILHOUETTE = 3
    }
}
