package com.ashrdev.aznd.ui.body3d

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sqrt

/**
 * Loop subdivision of a [BodyAsset], one level, part by part. Vertices of different parts are never shared. Vertices that sit at the same rest
 * position inside a part (UV seams, the two sides of a region cut) are treated as one for the geometry, so the surface stays closed, but each
 * side keeps its own texture coordinates. Open boundary edges (which include the rims and region seams listed in the asset's CRS1 chunk) are subdivided
 * as creases (the curve stays where it is and only slides along itself). Without a CRS1 chunk edges whose faces meet at more than the crease angle
 * are creased too; with one, those semi-sharp edges are subdivided smooth. All per-vertex data (including the sparse MRP1 morph deltas, which stay sparse: only new vertices next to a morph's support get an entry) is
 * interpolated to the new vertices; the original vertices keep their data and only move to the Loop position.
 */
object BodySubdivision {
    private const val WELD_SCALE = 1e5f

    /** Subdivides [asset] once; the result has [BodyAsset.lod] [lod]. */
    fun subdivide(asset: BodyAsset, lod: Int = asset.lod, creaseAngleDeg: Float = 50f): BodyAsset {
        val pos = asset.positions
        val idx = asset.indices
        val v0 = asset.vertexCount
        val cosCrease0 = cos(creaseAngleDeg * PI.toFloat() / 180f)
        val cosCrease = if (asset.extra?.creaseEdges != null) -2f else cosCrease0

        class PartWork(
            val evenPos: FloatArray,
            val pairs: IntArray,
            val edgePos: FloatArray,
            val edgeCount: Int
        )

        val work = ArrayList<PartWork>(asset.parts.size)
        val edgeIds = LongIntMap(asset.triCount * 2)
        for (part in asset.parts) {
            val vs = part.vertexStart
            val vc = part.vertexCount
            val ts = part.triStart
            val tc = part.triCount
            val weld = IntArray(vc)
            val wmap = LongIntMap(vc)
            var wn = 0
            for (i in 0 until vc) {
                val key = weldKey(pos, vs + i)
                var w = wmap.get(key, -1)
                if (w < 0) {
                    w = wn++
                    wmap.put(key, w)
                }
                weld[i] = w
            }
            val slots = LongArray(tc * 3)
            for (t in 0 until tc) for (e in 0 until 3) {
                val a = weld[idx[(ts + t) * 3 + e] - vs]
                val b = weld[idx[(ts + t) * 3 + (e + 1) % 3] - vs]
                val lo = minOf(a, b).toLong()
                val hi = maxOf(a, b).toLong()
                slots[t * 3 + e] = (lo shl 42) or (hi shl 21) or (t * 3 + e).toLong()
            }
            slots.sort()
            val nbrSum = FloatArray(wn * 3)
            val nbrCount = IntArray(wn)
            val creaseSum = FloatArray(wn * 3)
            val creaseCount = IntArray(wn)
            val pairs = IntArray(tc * 3 * 2)
            val edgePos = FloatArray(tc * 3 * 3)
            var ne = 0
            val mask21 = (1L shl 21) - 1
            var i = 0
            val n1 = FloatArray(3)
            val n2 = FloatArray(3)
            while (i < slots.size) {
                val edge = slots[i] shr 21
                var j = i + 1
                while (j < slots.size && slots[j] shr 21 == edge) j++
                val k = j - i
                val s0 = (slots[i] and mask21).toInt()
                val t0 = s0 / 3
                val e0 = s0 % 3
                val a = idx[(ts + t0) * 3 + e0]
                val b = idx[(ts + t0) * 3 + (e0 + 1) % 3]
                val wa = weld[a - vs]
                val wb = weld[b - vs]
                var crease = k != 2
                var c = -1
                var d = -1
                if (k == 2) {
                    val s1 = (slots[i + 1] and mask21).toInt()
                    c = idx[(ts + t0) * 3 + (e0 + 2) % 3]
                    d = idx[(ts + s1 / 3) * 3 + (s1 % 3 + 2) % 3]
                    faceNormal(pos, idx, (ts + t0) * 3, n1)
                    faceNormal(pos, idx, (ts + s1 / 3) * 3, n2)
                    if (n1[0] * n2[0] + n1[1] * n2[1] + n1[2] * n2[2] < cosCrease) crease = true
                }
                for (m in 0 until 3) {
                    nbrSum[wa * 3 + m] += pos[b * 3 + m]
                    nbrSum[wb * 3 + m] += pos[a * 3 + m]
                }
                nbrCount[wa]++
                nbrCount[wb]++
                if (crease) {
                    for (m in 0 until 3) {
                        creaseSum[wa * 3 + m] += pos[b * 3 + m]
                        creaseSum[wb * 3 + m] += pos[a * 3 + m]
                    }
                    creaseCount[wa]++
                    creaseCount[wb]++
                }
                for (q in i until j) {
                    val s = (slots[q] and mask21).toInt()
                    val p = idx[(ts + s / 3) * 3 + s % 3]
                    val r = idx[(ts + s / 3) * 3 + (s % 3 + 1) % 3]
                    val key = pairKey(p, r)
                    if (edgeIds.get(key, -1) >= 0) continue
                    edgeIds.put(key, ne)
                    pairs[ne * 2] = p
                    pairs[ne * 2 + 1] = r
                    for (m in 0 until 3) {
                        edgePos[ne * 3 + m] = if (crease) 0.5f * (pos[p * 3 + m] + pos[r * 3 + m])
                        else 0.375f * (pos[a * 3 + m] + pos[b * 3 + m]) + 0.125f * (pos[c * 3 + m] + pos[d * 3 + m])
                    }
                    ne++
                }
                i = j
            }
            val weldPos = FloatArray(wn * 3)
            val evenW = FloatArray(wn * 3)
            for (q in 0 until vc) for (m in 0 until 3) weldPos[weld[q] * 3 + m] = pos[(vs + q) * 3 + m]
            for (w in 0 until wn) {
                val cc = creaseCount[w]
                val n = nbrCount[w]
                for (m in 0 until 3) {
                    val self = weldPos[w * 3 + m]
                    evenW[w * 3 + m] = when {
                        cc == 0 && n > 0 -> {
                            val beta = if (n == 3) 3f / 16f else 3f / (8f * n)
                            (1f - n * beta) * self + beta * nbrSum[w * 3 + m]
                        }
                        cc == 2 -> 0.75f * self + 0.125f * creaseSum[w * 3 + m]
                        else -> self
                    }
                }
            }
            val even = FloatArray(vc * 3)
            for (q in 0 until vc) for (m in 0 until 3) even[q * 3 + m] = evenW[weld[q] * 3 + m]
            work.add(PartWork(even, pairs.copyOf(ne * 2), edgePos.copyOf(ne * 3), ne))
        }

        val newStart = IntArray(asset.parts.size)
        var v1 = 0
        for ((pi, part) in asset.parts.withIndex()) {
            newStart[pi] = v1
            v1 += part.vertexCount + work[pi].edgeCount
        }
        val newOfOld = IntArray(v0)
        for ((pi, part) in asset.parts.withIndex()) {
            for (q in 0 until part.vertexCount) newOfOld[part.vertexStart + q] = newStart[pi] + q
        }
        val edgeNew = LongIntMap(edgeIds.size)
        for ((pi, part) in asset.parts.withIndex()) {
            val w = work[pi]
            for (e in 0 until w.edgeCount) edgeNew.put(pairKey(w.pairs[e * 2], w.pairs[e * 2 + 1]), newStart[pi] + part.vertexCount + e)
        }

        val positions = FloatArray(v1 * 3)
        val boneIdx = ByteArray(v1 * 4)
        val boneW = ByteArray(v1 * 4)
        val partsOut = ArrayList<BodyPart>(asset.parts.size)
        var tri1 = 0
        for ((pi, part) in asset.parts.withIndex()) {
            val w = work[pi]
            val vc = part.vertexCount
            w.evenPos.copyInto(positions, newStart[pi] * 3)
            asset.boneIdx.copyInto(boneIdx, newStart[pi] * 4, part.vertexStart * 4, (part.vertexStart + vc) * 4)
            asset.boneW.copyInto(boneW, newStart[pi] * 4, part.vertexStart * 4, (part.vertexStart + vc) * 4)
            for (e in 0 until w.edgeCount) {
                val nv = newStart[pi] + vc + e
                w.edgePos.copyInto(positions, nv * 3, e * 3, e * 3 + 3)
                mergeBones(asset, w.pairs[e * 2], w.pairs[e * 2 + 1], boneIdx, boneW, nv)
            }
            partsOut.add(BodyPart(part.info, newStart[pi], vc + w.edgeCount, tri1, part.triCount * 4))
            tri1 += part.triCount * 4
        }

        val indices = IntArray(tri1 * 3)
        var o = 0
        for (part in asset.parts) {
            for (t in part.triStart until part.triStart + part.triCount) {
                val a = idx[t * 3]
                val b = idx[t * 3 + 1]
                val c = idx[t * 3 + 2]
                val na = newOfOld[a]
                val nb = newOfOld[b]
                val nc = newOfOld[c]
                val mab = edgeNew.get(pairKey(a, b), -1)
                val mbc = edgeNew.get(pairKey(b, c), -1)
                val mca = edgeNew.get(pairKey(c, a), -1)
                indices[o++] = na; indices[o++] = mab; indices[o++] = mca
                indices[o++] = nb; indices[o++] = mbc; indices[o++] = mab
                indices[o++] = nc; indices[o++] = mca; indices[o++] = mbc
                indices[o++] = mab; indices[o++] = mbc; indices[o++] = mca
            }
        }

        fun channel(src: FloatArray?, stride: Int, normalise: Boolean = false): FloatArray? {
            if (src == null) return null
            val out = FloatArray(v1 * stride)
            for (a in 0 until v0) src.copyInto(out, newOfOld[a] * stride, a * stride, a * stride + stride)
            for ((pi, part) in asset.parts.withIndex()) {
                val w = work[pi]
                for (e in 0 until w.edgeCount) {
                    val nv = newStart[pi] + part.vertexCount + e
                    val a = w.pairs[e * 2]
                    val b = w.pairs[e * 2 + 1]
                    for (m in 0 until stride) out[nv * stride + m] = 0.5f * (src[a * stride + m] + src[b * stride + m])
                    if (normalise) {
                        val l = sqrt(out[nv * 3] * out[nv * 3] + out[nv * 3 + 1] * out[nv * 3 + 1] + out[nv * 3 + 2] * out[nv * 3 + 2])
                        if (l > 1e-6f) for (m in 0 until 3) out[nv * 3 + m] /= l
                    }
                }
            }
            return out
        }

        val morphs = asset.morphs?.let { set ->
            val dense = FloatArray(v0 * 3)
            val has = BooleanArray(v0)
            BodyMorphSet(set.morphs.map { m ->
                for (i in 0 until m.count) {
                    val a = m.vertex[i]
                    has[a] = true
                    for (k in 0 until 3) dense[a * 3 + k] = m.delta[i * 3 + k]
                }
                val idxOut = ArrayList<Int>(m.count * 2)
                val dOut = ArrayList<Float>(m.count * 6)
                for (i in 0 until m.count) {
                    idxOut.add(newOfOld[m.vertex[i]])
                    for (k in 0 until 3) dOut.add(m.delta[i * 3 + k])
                }
                for ((pi, part) in asset.parts.withIndex()) {
                    val w = work[pi]
                    for (e in 0 until w.edgeCount) {
                        val a = w.pairs[e * 2]
                        val b = w.pairs[e * 2 + 1]
                        if (!has[a] && !has[b]) continue
                        idxOut.add(newStart[pi] + part.vertexCount + e)
                        for (k in 0 until 3) dOut.add(0.5f * (dense[a * 3 + k] + dense[b * 3 + k]))
                    }
                }
                for (i in 0 until m.count) {
                    val a = m.vertex[i]
                    has[a] = false
                    for (k in 0 until 3) dense[a * 3 + k] = 0f
                }
                BodyMorph(m.name, m.kind, m.drivers, idxOut.toIntArray(), dOut.toFloatArray())
            }, set.limits)
        }
        val extra = asset.extra?.let { x ->
            BodyExtraData(
                thickness = channel(x.thickness, 1),
                seamDistance = channel(x.seamDistance, 1),
                intersectionMask = channel(x.intersectionMask, 1),
                insertionT = channel(x.insertionT, 1),
                attachmentMask = channel(x.attachmentMask, 1),
                fibreDir = channel(x.fibreDir, 3, true),
                fibreAcross = channel(x.fibreAcross, 1),
                landmarks = x.landmarks,
                landmarkWeights = x.landmarkWeights?.let { l ->
                    val cv = IntArray(v1 * 2) { 255 }
                    val pt = IntArray(v1 * 2)
                    val wt = FloatArray(v1 * 2)
                    for (a in 0 until v0) for (k in 0 until 2) {
                        val n = newOfOld[a] * 2 + k
                        cv[n] = l.curve[a * 2 + k]; pt[n] = l.point[a * 2 + k]; wt[n] = l.weight[a * 2 + k]
                    }
                    for ((pi, part) in asset.parts.withIndex()) for (e in 0 until work[pi].edgeCount) {
                        val nv = newStart[pi] + part.vertexCount + e
                        val a = work[pi].pairs[e * 2]
                        val b = work[pi].pairs[e * 2 + 1]
                        val src = if (l.weight[a * 2] >= l.weight[b * 2]) a else b
                        for (k in 0 until 2) {
                            cv[nv * 2 + k] = l.curve[src * 2 + k]; pt[nv * 2 + k] = l.point[src * 2 + k]; wt[nv * 2 + k] = l.weight[src * 2 + k] * 0.5f
                        }
                    }
                    BodyLandmarkWeights(cv, pt, wt)
                },
                creaseEdges = null,
                creaseFlags = null,
                abShare = channel(x.abShare, 1),
                tendon = channel(x.tendon, 1),
                strands = channel(x.strands, 2)
            )
        }
        return BodyAsset(
            lod, asset.bones, partsOut, positions, boneIdx, boneW,
            channel(asset.muscularDelta, 3)!!, indices, channel(asset.uv, 2), extra, morphs
        )
    }

    private fun mergeBones(asset: BodyAsset, a: Int, b: Int, idxOut: ByteArray, wOut: ByteArray, nv: Int) {
        val ids = IntArray(8)
        val ws = FloatArray(8)
        var n = 0
        for (src in intArrayOf(a, b)) for (k in 0 until 4) {
            val w = (asset.boneW[src * 4 + k].toInt() and 0xFF) * 0.5f
            if (w <= 0f) continue
            val id = asset.boneIdx[src * 4 + k].toInt() and 0xFF
            var found = -1
            for (q in 0 until n) if (ids[q] == id) found = q
            if (found >= 0) ws[found] += w else { ids[n] = id; ws[n] = w; n++ }
        }
        val chosen = IntArray(4) { -1 }
        for (k in 0 until minOf(4, n)) {
            var best = -1
            for (q in 0 until n) if (chosen.indexOf(q) < 0 && (best < 0 || ws[q] > ws[best])) best = q
            chosen[k] = best
        }
        var total = 0f
        for (k in 0 until 4) if (chosen[k] >= 0) total += ws[chosen[k]]
        if (total <= 0f) return
        var sum = 0
        var heaviest = 0
        for (k in 0 until 4) {
            val q = chosen[k]
            if (q < 0) continue
            val w = round(ws[q] / total * 255f).toInt()
            idxOut[nv * 4 + k] = ids[q].toByte()
            wOut[nv * 4 + k] = w.toByte()
            sum += w
            if (w > (wOut[nv * 4 + heaviest].toInt() and 0xFF)) heaviest = k
        }
        wOut[nv * 4 + heaviest] = ((wOut[nv * 4 + heaviest].toInt() and 0xFF) + 255 - sum).toByte()
    }

    private fun pairKey(a: Int, b: Int): Long = (minOf(a, b).toLong() shl 32) or maxOf(a, b).toLong()

    private fun weldKey(p: FloatArray, v: Int): Long {
        fun q(c: Int) = (round(p[v * 3 + c] * WELD_SCALE).toInt() + (1 shl 20)).toLong() and 0x1FFFFF
        return (q(0) shl 42) or (q(1) shl 21) or q(2)
    }

    private fun faceNormal(p: FloatArray, idx: IntArray, t: Int, out: FloatArray) {
        val a = idx[t] * 3
        val b = idx[t + 1] * 3
        val c = idx[t + 2] * 3
        val e1x = p[b] - p[a]; val e1y = p[b + 1] - p[a + 1]; val e1z = p[b + 2] - p[a + 2]
        val e2x = p[c] - p[a]; val e2y = p[c + 1] - p[a + 1]; val e2z = p[c + 2] - p[a + 2]
        val nx = e1y * e2z - e1z * e2y
        val ny = e1z * e2x - e1x * e2z
        val nz = e1x * e2y - e1y * e2x
        val l = sqrt(nx * nx + ny * ny + nz * nz)
        if (l < 1e-20f) {
            out[0] = 0f; out[1] = 0f; out[2] = 0f
        } else {
            out[0] = nx / l; out[1] = ny / l; out[2] = nz / l
        }
    }
}

/** Open-addressing map from non-negative longs to ints. */
internal class LongIntMap(expected: Int) {
    private var keys: LongArray
    private var vals: IntArray
    private var mask: Int
    var size = 0
        private set

    init {
        var cap = 16
        while (cap < expected * 2 + 2) cap = cap shl 1
        keys = LongArray(cap) { -1L }
        vals = IntArray(cap)
        mask = cap - 1
    }

    private fun slot(key: Long): Int {
        var h = key * -7046029254386353131L
        h = h xor (h ushr 32)
        return h.toInt() and mask
    }

    fun get(key: Long, default: Int): Int {
        var s = slot(key)
        while (true) {
            val k = keys[s]
            if (k == key) return vals[s]
            if (k == -1L) return default
            s = (s + 1) and mask
        }
    }

    fun put(key: Long, value: Int) {
        if ((size + 1) * 2 > keys.size) grow()
        var s = slot(key)
        while (true) {
            val k = keys[s]
            if (k == key) {
                vals[s] = value
                return
            }
            if (k == -1L) {
                keys[s] = key
                vals[s] = value
                size++
                return
            }
            s = (s + 1) and mask
        }
    }

    private fun grow() {
        val ok = keys
        val ov = vals
        keys = LongArray(ok.size * 2) { -1L }
        vals = IntArray(ok.size * 2)
        mask = keys.size - 1
        size = 0
        for (i in ok.indices) if (ok[i] != -1L) put(ok[i], ov[i])
    }
}
