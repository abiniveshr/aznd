package com.ashrdev.aznd.ui.body3d

import androidx.compose.ui.graphics.ImageBitmap
import com.ashrdev.aznd.platform.AppAssets
import com.ashrdev.aznd.ui.body3d.gpu.BodyGpuGeometry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * A bone of the rest-pose armature. [rest] is the 4x4 bone matrix in armature space, column-major,
 * with the bone's Y axis running along the bone.
 */
class BodyBone(
    val name: String,
    val parent: Int,
    val head: FloatArray,
    val tail: FloatArray,
    val rest: FloatArray
)

/** A named run of vertices and triangles in a [BodyAsset]. Vertices are never shared between parts. */
class BodyPart(
    val info: BodyPartInfo,
    val vertexStart: Int,
    val vertexCount: Int,
    val triStart: Int,
    val triCount: Int
) {
    val name: String get() = info.name
    val isBone: Boolean get() = info.isBone
}

/**
 * The body model in its rest pose, as read from the bundled body files.
 *
 * Coordinates are metres in armature space (Z up, the body faces -Y, its left side is +X).
 * [muscularDelta] is the per-vertex offset to a fully muscled shape, in metres, three floats a vertex.
 */
class BodyAsset(
    val lod: Int,
    val bones: List<BodyBone>,
    val parts: List<BodyPart>,
    val positions: FloatArray,
    val boneIdx: ByteArray,
    val boneW: ByteArray,
    val muscularDelta: FloatArray,
    val indices: IntArray,
    /** Texture coordinates, two floats a vertex, 0..1 with the origin bottom-left; null in version 1 files. */
    val uv: FloatArray? = null,
    /** Version 3 tagged chunks (null when the file has none, or not this chunk), see BODY_FORMAT.md. */
    val extra: BodyExtraData? = null,
    /** Chunk MRP1: precomputed growth morphs (sparse per-vertex deltas); null when the file has none, then muscles only follow the muscularity blend. */
    val morphs: BodyMorphSet? = null
) {
    val vertexCount: Int get() = positions.size / 3
    val triCount: Int get() = indices.size / 3

    /** Index of the part each triangle belongs to. */
    val partOfTri: ShortArray = ShortArray(triCount).also { out ->
        parts.forEachIndexed { i, p -> out.fill(i.toShort(), p.triStart, p.triStart + p.triCount) }
    }

    /** Names of muscle parts that [BodyParts] knows nothing about. */
    val unmappedParts: List<String> = parts.filter { !it.isBone && BodyParts.isUnknownMuscle(it.name) }.map { it.name }

    /** Unique edges, see [BodyEdges]. */
    val edges: BodyEdges by lazy(LazyThreadSafetyMode.PUBLICATION) { BodyEdges.build(this) }

    /** The bundled file this was read from and its version; two assets of one source have the same vertices and triangles. Null for a subdivided one. */
    internal var source: String? = null

    /** What [gpuGeometry] gives when it is known already, as from the store of finished figures. */
    internal var knownGeometry: BodyGpuGeometry? = null

    /** Buffers and attributes the GPU renderer derives from the rest pose, see [BodyGpuGeometry]. */
    internal val gpuGeometry: BodyGpuGeometry by lazy(LazyThreadSafetyMode.PUBLICATION) { knownGeometry ?: BodyGpuGeometry.of(this) }

    /** Whether [other] is the same model, even if it was read another time. */
    internal fun sameModel(other: BodyAsset): Boolean = this === other || (source != null && source == other.source)

    /** Fibre lines of the muscles, see [BodyFibres]. */
    val fibres: BodyFibres by lazy(LazyThreadSafetyMode.PUBLICATION) { BodyFibres.build(this) }

    /** The lowest slip of the chest, see [BodyPectoralSlip], and how thick the whole of it may be, see [BodyPectoralSlab]. */
    /** How far along its fibres every vertex lies, see [MuscleLength]. */
    internal val along: FloatArray? by lazy(LazyThreadSafetyMode.PUBLICATION) { MuscleLength.of(this) }
    internal val anchors: BodyAnchors by lazy(LazyThreadSafetyMode.PUBLICATION) { BodyAnchors(this) }
    internal val pectoralSlip: BodyPectoralSlip by lazy(LazyThreadSafetyMode.PUBLICATION) { BodyPectoralSlip(this) }
    internal val pectoralSlab: BodyPectoralSlab by lazy(LazyThreadSafetyMode.PUBLICATION) { BodyPectoralSlab(this) }
    /** The muscles of the upper arm as this asset has them, see [BodyUpperArm]. */
    internal val upperArm: BodyUpperArm by lazy(LazyThreadSafetyMode.PUBLICATION) { BodyUpperArm(this) }
}

/** Data for future sliders, parsed but not used yet: THK1 local thickness (m), SEP1 distance to the neighbouring muscle (m) and tendinous-intersection groove mask, INS1 origin-to-insertion position and attachment mask. */
/** One landmark polyline (rest pose, metres), e.g. linea_alba_left, intersection_left_0, pec_lower_border_left, lat_outline_left, erector_ridge_left. */
class BodyLandmarkCurve(val id: Int, val name: String, val points: FloatArray)

/** LMK1 per-vertex influence: up to two (curve, point index, weight) triples; curve 255 = none. */
class BodyLandmarkWeights(val curve: IntArray, val point: IntArray, val weight: FloatArray)

class BodyExtraData(
    val thickness: FloatArray?,
    val seamDistance: FloatArray?,
    val intersectionMask: FloatArray?,
    val insertionT: FloatArray?,
    val attachmentMask: FloatArray?,
    /** FIB1: unit direction of the muscle bundles per vertex on the resting surface (xyz), with the pennation of the muscle; its sign means nothing */
    val fibreDir: FloatArray? = null,
    /** FIB1: how fast the first of the [strands] grows over the resting surface: about 1, more where a fan closes up; 0 on bones */
    val fibrePitch: FloatArray? = null,
    val landmarks: List<BodyLandmarkCurve>? = null,
    val landmarkWeights: BodyLandmarkWeights? = null,
    /** CRS1: feature edges of the file, vertex index pairs (two ints an edge); see [creaseFlags] */
    val creaseEdges: IntArray? = null,
    /** CRS1: per edge, bit0 open part boundary, bit1 dihedral over 50 degrees (semi-sharp), bit2 region-split seam */
    val creaseFlags: ByteArray? = null,
    /** ABD1: per vertex, how much of the relief of the abs it takes (1 on the front of the belly wall, 0 behind the muscle), see [AbRelief] */
    val abShare: FloatArray? = null,
    /** TEN1: per vertex, 0 muscle belly .. 1 tendon or tendon sheet */
    val tendon: FloatArray? = null,
    /** STR1: per vertex the place across the muscle bundles, the same all along a bundle, and the place along them, in metres */
    val strands: FloatArray? = null
)

/**
 * Unique triangle edges of an asset, grouped by part. Edge i joins vertices [a] and [b] and borders the
 * triangles [t0] and [t1] (-1 for a boundary edge), which lets the renderer draw only edges of front-facing triangles.
 */
class BodyEdges(
    val a: IntArray,
    val b: IntArray,
    val t0: IntArray,
    val t1: IntArray,
    /** First edge of each part, plus the total as a last entry. */
    val partStart: IntArray
) {
    val count: Int get() = a.size

    companion object {

        fun build(asset: BodyAsset): BodyEdges {
            val idx = asset.indices
            val tris = asset.triCount
            val keys = LongArray(tris * 3)
            var k = 0
            for (t in 0 until tris) {
                for (e in 0 until 3) {
                    val u = idx[t * 3 + e]
                    val v = idx[t * 3 + (e + 1) % 3]
                    val lo = minOf(u, v).toLong()
                    val hi = maxOf(u, v).toLong()
                    keys[k++] = (lo shl 43) or (hi shl 22) or t.toLong()
                }
            }
            keys.sort()
            val mask = (1L shl 22) - 1
            val a = IntArray(keys.size)
            val b = IntArray(keys.size)
            val t0 = IntArray(keys.size)
            val t1 = IntArray(keys.size)
            var n = 0
            var i = 0
            while (i < keys.size) {
                val edge = keys[i] ushr 22
                var j = i + 1
                while (j < keys.size && keys[j] ushr 22 == edge) j++
                a[n] = (edge ushr 21).toInt()
                b[n] = (edge and ((1L shl 21) - 1)).toInt()
                t0[n] = (keys[i] and mask).toInt()
                t1[n] = if (j - i > 1) (keys[i + 1] and mask).toInt() else -1
                n++
                i = j
            }
            val partOfVertex = ShortArray(asset.vertexCount)
            asset.parts.forEachIndexed { p, part ->
                partOfVertex.fill(p.toShort(), part.vertexStart, part.vertexStart + part.vertexCount)
            }
            val partStart = IntArray(asset.parts.size + 1)
            for (e in 0 until n) partStart[partOfVertex[a[e]] + 1]++
            for (p in 0 until asset.parts.size) partStart[p + 1] += partStart[p]
            return BodyEdges(a.copyOf(n), b.copyOf(n), t0.copyOf(n), t1.copyOf(n), partStart)
        }
    }
}

/** Reader for the AZBM binary format (see BODY_FORMAT.md), little-endian. */
internal class LeReader(private val d: ByteArray) {
    var pos = 0

    fun u8(): Int = d[pos++].toInt() and 0xFF

    fun u16(): Int {
        val p = pos
        pos = p + 2
        return (d[p].toInt() and 0xFF) or ((d[p + 1].toInt() and 0xFF) shl 8)
    }

    fun i16(): Int = u16().toShort().toInt()

    fun i32(): Int {
        val p = pos
        pos = p + 4
        return (d[p].toInt() and 0xFF) or ((d[p + 1].toInt() and 0xFF) shl 8) or ((d[p + 2].toInt() and 0xFF) shl 16) or (d[p + 3].toInt() shl 24)
    }

    fun f32(): Float = Float.fromBits(i32())

    fun string(len: Int): String = d.decodeToString(pos, pos + len).also { pos += len }

    fun floats(n: Int) = FloatArray(n) { f32() }

    /** The next [len] bytes as their own reader. */
    fun slice(len: Int) = LeReader(d.copyOfRange(pos, pos + len))
}

object BodyAssetParser {
    /** Reads a body file. [level] is its level of detail when the file does not say it itself. */
    fun parse(bytes: ByteArray, level: Int? = null): BodyAsset {
        val r = LeReader(bytes)
        require(r.string(4) == "AZBM") { "not a body asset" }
        val version = r.u16()
        require(version in 1..3) { "unsupported body asset version $version" }
        val lod = r.u16()
        val boneCount = r.u16()
        val bones = List(boneCount) {
            val name = r.string(r.u8())
            val parent = r.i16()
            val head = r.floats(3)
            val tail = r.floats(3)
            BodyBone(name, parent, head, tail, r.floats(16))
        }
        val partCount = r.u16()
        class RawPart(val name: String, val kind: Int, val side: Int, val vs: Int, val vc: Int, val ts: Int, val tc: Int)
        val raw = List(partCount) {
            val name = r.string(r.u8())
            val kind = r.u8()
            val side = r.u8()
            val vs = r.i32()
            val vc = r.i32()
            val ts = r.i32()
            val tc = r.i32()
            r.pos += 12 // centroid
            RawPart(name, kind, side, vs, vc, ts, tc)
        }
        val v = r.i32()
        val t = r.i32()
        val positions = r.floats(v * 3)
        val boneIdx = bytes.copyOfRange(r.pos, r.pos + v * 4).also { r.pos += v * 4 }
        val boneW = bytes.copyOfRange(r.pos, r.pos + v * 4).also { r.pos += v * 4 }
        val hasMuscular = r.u8() == 1
        val delta = FloatArray(v * 3)
        if (hasMuscular) for (i in delta.indices) delta[i] = r.i16() * 0.0001f
        val indices = IntArray(t * 3) { r.i32() }
        val uv = if (version >= 2 && r.u8() == 1) r.floats(v * 2) else null
        var thk: FloatArray? = null
        var sep: FloatArray? = null
        var sepx: FloatArray? = null
        var insT: FloatArray? = null
        var insA: FloatArray? = null
        var fib: FloatArray? = null
        var fibS: FloatArray? = null
        var lmk: List<BodyLandmarkCurve>? = null
        var lmkW: BodyLandmarkWeights? = null
        var morphs: BodyMorphSet? = null
        var abd: FloatArray? = null
        var crs: IntArray? = null
        var crsFlags: ByteArray? = null
        var ten: FloatArray? = null
        var strands: FloatArray? = null
        if (version >= 3) {
            // tagged chunks until EOF: [u8[4] tag][u32 length][payload]; unknown tags are skipped
            while (r.pos + 8 <= bytes.size) {
                val tag = r.string(4)
                val len = r.i32()
                val end = r.pos + len
                when (tag) {
                    "THK1" -> thk = FloatArray(v) { r.u8() * (0.1f / 255f) }
                    "SEP1" -> {
                        sep = FloatArray(v) { r.u8() * 0.0001f }
                        sepx = FloatArray(v) { r.u8() * (1f / 255f) }
                    }
                    "INS1" -> {
                        insT = FloatArray(v) { r.u8() * (1f / 255f) }
                        insA = FloatArray(v) { r.u8() * (1f / 255f) }
                    }
                    "FIB1" -> {
                        fib = FloatArray(v * 3) { r.u8().toByte() * (1f / 127f) }
                        fibS = FloatArray(v) { (r.u8() or (r.u8() shl 8)) * 0.0001f }
                    }
                    "LMK1" -> {
                        val nc = r.u16()
                        lmk = List(nc) {
                            val id = r.u8()
                            val name = r.string(r.u8())
                            val np = r.u16()
                            BodyLandmarkCurve(id, name, r.floats(np * 3))
                        }
                        val cv = IntArray(v * 2); val pt = IntArray(v * 2); val wt = FloatArray(v * 2)
                        for (i in 0 until v) for (k in 0 until 2) {
                            cv[i * 2 + k] = r.u8(); pt[i * 2 + k] = r.u8(); wt[i * 2 + k] = r.u8() * (1f / 255f)
                        }
                        lmkW = BodyLandmarkWeights(cv, pt, wt)
                    }
                    "TEN1" -> ten = FloatArray(v) { r.u8() * (1f / 255f) }
                    "STR1" -> strands = FloatArray(v * 2) { r.u16().toShort() * 2e-5f }
                    "ABD1" -> abd = FloatArray(v) { r.u8() * (1f / 255f) }
                    "MRP1" -> morphs = BodyMorphSet.read(r.slice(len))
                    "MPS1" -> morphs = morphs?.let { BodyMorphSet(it.morphs, BodyMorphLimit.read(r.slice(len), it)) }
                    "CRS1" -> {
                        val n = r.i32()
                        val e = IntArray(n * 2)
                        val f = ByteArray(n)
                        for (i in 0 until n) {
                            e[i * 2] = r.i32()
                            e[i * 2 + 1] = r.i32()
                            f[i] = r.u8().toByte()
                        }
                        crs = e
                        crsFlags = f
                    }
                }
                r.pos = end
            }
        }
        val extra = if (thk != null || sep != null || insT != null || crs != null) BodyExtraData(thk, sep, sepx, insT, insA, fib, fibS, lmk, lmkW, crs, crsFlags, abd, ten, strands) else null
        val parts = raw.map { p ->
            val side = when (p.side) {
                1 -> Side.LEFT
                2 -> Side.RIGHT
                else -> Side.CENTRE
            }
            BodyPart(BodyParts.info(p.name, p.kind == 1, side), p.vs, p.vc, p.ts, p.tc)
        }
        // the draft is too coarse to work the growth of the deltoids out on: its file has that of the high level
        val chest = morphs?.let { BodyPectoral.grown(it, parts, positions, indices) }
        val grown = (if (level == BodyQuality.DRAFT) chest else chest?.let { BodyDeltoid.grown(it, bones, parts, positions, indices, insT) })?.let { BodyDeltoid.wasted(it, parts, positions) }
        val asset = BodyAsset(level ?: lod, bones, parts, positions, boneIdx, boneW, delta, indices, uv, extra, grown)
        asset.unmappedParts.forEach { println("body3d: no muscle mapping for part '$it'") }
        return asset
    }
}

/** Loads and caches the bundled body assets and normal maps, one per level of detail (0 low, 1 medium, 2 high and, subdivided at load time, ultra). */
object BodyAssets {
    private val mutex = Mutex()
    private val cache = HashMap<Int, BodyAsset>()
    private val maps = HashMap<Int, List<ImageBitmap>?>()

    suspend fun load(lod: Int): BodyAsset = mutex.withLock {
        cache.getOrPut(lod) {
            withContext(Dispatchers.Default) {
                BodyAssetParser.parse(AppAssets.readBytes("body/${BodyQuality.fileOf(lod)}.bin"), lod).also { it.source = "${version()}/$lod" }
            }
        }
    }

    private var knownVersion: String? = null

    /** The version of the bundled body files: changes whenever one of them does. Reads a small file the first time. */
    fun version(): String = knownVersion ?: AppAssets.readText("body/version.txt").trim().also { knownVersion = it }

    private val subdivided = HashMap<Int, BodyAsset>()

    /** The asset of a quality level: the bundled file, or for a subdivided level that file subdivided once (built once, off the main thread, and kept). */
    suspend fun load(quality: BodyQuality): BodyAsset {
        if (!quality.subdivided) return load(quality.lod)
        val base = load(quality.lod)
        return mutex.withLock {
            subdivided.getOrPut(quality.lod) {
                withContext(Dispatchers.Default) {
                    try {
                        BodySubdivision.subdivide(base)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        // not enough memory for the subdivided body: the level below looks almost the same
                        println("body3d: could not subdivide the body: ${e.message}")
                        base
                    }
                }
            }
        }
    }

    /** The full-size normal map of a level of detail for the GPU, decoded and not kept; null when there is none or it cannot be read. */
    suspend fun decodeNormalMap(lod: Int): ImageBitmap? {
        if (lod !in 0..1) return null
        return try {
            withContext(Dispatchers.Default) { AppAssets.readBytes("body/${BodyQuality.fileOf(lod)}_nrm.webp").decodeToImageBitmap() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            println("body3d: could not load normal map lod $lod: ${e.message}")
            null
        }
    }

    /** The object-space normal map of a level of detail with its smaller copies (largest first), or null when there is none or it cannot be read. */
    suspend fun loadNormalMap(lod: Int): List<ImageBitmap>? {
        if (lod !in 0..1) return null
        return mutex.withLock {
            if (maps.containsKey(lod)) return@withLock maps[lod]
            val bitmap = try {
                withContext(Dispatchers.Default) { normalMapLevels(AppAssets.readBytes("body/${BodyQuality.fileOf(lod)}_nrm.webp").decodeToImageBitmap()) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                println("body3d: could not load normal map lod $lod: ${e.message}")
                null
            }
            maps[lod] = bitmap
            bitmap
        }
    }
}
