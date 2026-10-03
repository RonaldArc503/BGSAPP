package com.ronaldcolocho.guerrerobarbershop.facefilter

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.exp
import kotlin.math.hypot

/** Distances are in upright image coordinates; ratios do not depend on camera resolution. */
data class FaceProportions(
    val length: Float,
    val forehead: Float,
    val temples: Float,
    val cheeks: Float,
    val jaw: Float,
    val chin: Float,
    val jawAngle: Float,
    val asymmetry: Float
) {
    val lengthRatio get() = length / cheeks
    val foreheadRatio get() = forehead / cheeks
    val templeRatio get() = temples / cheeks
    val jawRatio get() = jaw / cheeks
    val chinRatio get() = chin / jaw

    fun valid(): Boolean = listOf(length, forehead, temples, cheeks, jaw, chin, jawAngle, asymmetry,
        lengthRatio, foreheadRatio, templeRatio, jawRatio, chinRatio).all { it.isFinite() } &&
        cheeks > .01f && jaw > .01f && lengthRatio in .85f..2.25f &&
        foreheadRatio in .55f..1.2f && templeRatio in .55f..1.25f &&
        jawRatio in .45f..1.15f && chinRatio in .25f..1.1f &&
        jawAngle in 65f..165f && asymmetry < .22f
}

internal data class MorphologyResult(
    val shape: FaceMorphology,
    val confidence: Float,
    val measurements: FaceProportions?,
    val runnerUp: FaceMorphology? = null
)

internal class FaceProportionsExtractor {
    private val required = intArrayOf(10, 152, 54, 284, 103, 332, 127, 356, 234, 454,
        93, 323, 172, 397, 149, 378)
    fun extract(points: List<TrackedLandmark>, imageAspect: Float): FaceProportions? {
        if (points.size < 455 || !imageAspect.isFinite() || imageAspect <= 0f) return null
        if (required.any { i -> !points[i].x.isFinite() || !points[i].y.isFinite() ||
                points[i].x !in 0f..1f || points[i].y !in 0f..1f }) return null
        fun x(i: Int) = points[i].x * imageAspect
        fun y(i: Int) = points[i].y
        val dx = x(152) - x(10)
        val dy = y(152) - y(10)
        val length = hypot(dx, dy)
        if (length < .01f) return null
        val perpendicularX = -dy / length
        val perpendicularY = dx / length
        fun lateral(i: Int) = (x(i) - x(10)) * perpendicularX + (y(i) - y(10)) * perpendicularY
        fun width(a: Int, b: Int) = abs(lateral(a) - lateral(b))
        fun angle(a: Int, vertex: Int, b: Int): Float {
            val ax = x(a) - x(vertex); val ay = y(a) - y(vertex)
            val bx = x(b) - x(vertex); val by = y(b) - y(vertex)
            val denominator = hypot(ax, ay) * hypot(bx, by)
            return if (denominator < .0001f) Float.NaN else Math.toDegrees(
                acos(((ax * bx + ay * by) / denominator).coerceIn(-1f, 1f)).toDouble()
            ).toFloat()
        }
        val left = abs(lateral(234)); val right = abs(lateral(454))
        val result = FaceProportions(
            length = length,
            forehead = (width(54, 284) + width(103, 332)) / 2f,
            temples = width(127, 356),
            cheeks = maxOf(width(234, 454), width(93, 323)),
            jaw = width(172, 397),
            chin = width(149, 378),
            jawAngle = (angle(234, 172, 152) + angle(454, 397, 152)) / 2f,
            asymmetry = abs(left - right) / (left + right).coerceAtLeast(.0001f)
        )
        return result.takeIf { it.valid() }
    }
}

/** Compares independent proportion bands. An unclear match stays UNKNOWN. */
internal class FaceProportionsClassifier {
    private data class Prototype(val shape: FaceMorphology, val values: FloatArray)
    private val prototypes = listOf(
        Prototype(FaceMorphology.ROUND, floatArrayOf(1.15f, .94f, .95f, .81f, .77f, 130f)),
        Prototype(FaceMorphology.OVAL, floatArrayOf(1.43f, .93f, .94f, .78f, .70f, 118f)),
        Prototype(FaceMorphology.SQUARE, floatArrayOf(1.22f, .97f, .98f, .94f, .86f, 105f)),
        Prototype(FaceMorphology.RECTANGULAR, floatArrayOf(1.68f, .97f, .98f, .92f, .84f, 112f)),
        Prototype(FaceMorphology.TRIANGULAR, floatArrayOf(1.29f, .77f, .82f, 1.01f, .83f, 110f)),
        Prototype(FaceMorphology.HEART, floatArrayOf(1.39f, 1.05f, 1.00f, .66f, .58f, 120f)),
        Prototype(FaceMorphology.DIAMOND, floatArrayOf(1.43f, .77f, .83f, .69f, .57f, 119f))
    )
    private val tolerance = floatArrayOf(.22f, .15f, .15f, .13f, .15f, 24f)
    private val weight = floatArrayOf(1.5f, .8f, .8f, 1.3f, .7f, .35f)

    fun classify(m: FaceProportions?): MorphologyResult {
        if (m == null || !m.valid()) return MorphologyResult(FaceMorphology.UNKNOWN, 0f, null)
        val values = floatArrayOf(m.lengthRatio, m.foreheadRatio, m.templeRatio,
            m.jawRatio, m.chinRatio, m.jawAngle)
        val ranked = prototypes.map { prototype ->
            val error = values.indices.sumOf { i ->
                val delta = (values[i] - prototype.values[i]) / tolerance[i]
                (delta * delta * weight[i]).toDouble()
            }.toFloat() / weight.sum()
            prototype.shape to exp(-error.toDouble()).toFloat()
        }.sortedByDescending { it.second }
        val best = ranked[0]; val second = ranked[1]
        val separation = (best.second - second.second) / best.second.coerceAtLeast(.0001f)
        val confidence = (best.second * (.5f + .5f * separation) *
            (1f - m.asymmetry).coerceIn(0f, 1f)).coerceIn(0f, 1f)
        val clear = best.second >= .40f && separation >= .13f && confidence >= .27f
        return MorphologyResult(if (clear) best.first else FaceMorphology.UNKNOWN,
            confidence, m, second.first)
    }
}

/** Averages coherent measurements, rather than voting on potentially wrong labels. */
internal class StableProportions {
    private val samples = ArrayDeque<Pair<Long, FaceProportions>>()
    private var start = -1L
    private var last = -1L
    var progress = 0f
        private set

    fun reset() { samples.clear(); start = -1L; last = -1L; progress = 0f }

    fun observe(time: Long, value: FaceProportions): FaceProportions? {
        if (last >= 0 && (time <= last || time - last > 600L)) reset()
        val previous = samples.lastOrNull()?.second
        if (previous != null && (abs(value.lengthRatio - previous.lengthRatio) > .09f ||
                    abs(value.jawRatio - previous.jawRatio) > .08f ||
                    abs(value.foreheadRatio - previous.foreheadRatio) > .08f)) reset()
        if (start < 0) start = time
        last = time
        samples.addLast(time to value)
        while (samples.size > 8) samples.removeFirst()
        progress = ((time - start) / 900f).coerceIn(0f, 1f)
        if (progress < 1f || samples.size < 5) return null
        fun mean(read: (FaceProportions) -> Float) = samples.map { read(it.second) }.average().toFloat()
        val average = FaceProportions(mean { it.length }, mean { it.forehead }, mean { it.temples },
            mean { it.cheeks }, mean { it.jaw }, mean { it.chin }, mean { it.jawAngle }, mean { it.asymmetry })
        return average.takeIf { it.valid() }
    }
}
