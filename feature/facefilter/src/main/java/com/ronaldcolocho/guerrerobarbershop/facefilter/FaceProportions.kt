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

/** Compares independent proportion bands with eligibility penalties to avoid default ROUND bias. */
internal class FaceProportionsClassifier {
    private data class Prototype(val shape: FaceMorphology, val values: FloatArray)
    private val prototypes = listOf(
        Prototype(FaceMorphology.ROUND, floatArrayOf(1.14f, .93f, .94f, .81f, .77f, 131f)),
        Prototype(FaceMorphology.OVAL, floatArrayOf(1.34f, .92f, .93f, .77f, .70f, 123f)),
        Prototype(FaceMorphology.SQUARE, floatArrayOf(1.18f, .96f, .97f, .91f, .84f, 113f)),
        Prototype(FaceMorphology.RECTANGULAR, floatArrayOf(1.48f, .95f, .96f, .89f, .82f, 115f)),
        Prototype(FaceMorphology.TRIANGULAR, floatArrayOf(1.27f, .80f, .83f, .95f, .81f, 114f)),
        Prototype(FaceMorphology.HEART, floatArrayOf(1.34f, 1.00f, .97f, .68f, .59f, 122f)),
        Prototype(FaceMorphology.DIAMOND, floatArrayOf(1.36f, .80f, .84f, .70f, .58f, 121f))
    )
    private val tolerance = floatArrayOf(.15f, .11f, .11f, .10f, .12f, 14f)
    private val weight = floatArrayOf(1.60f, .85f, .80f, 1.35f, .80f, .60f)

    private fun eligibilityPenalty(shape: FaceMorphology, m: FaceProportions): Float = when (shape) {
        FaceMorphology.ROUND -> {
            var penalty = 0f
            if (m.lengthRatio > 1.23f) penalty += (m.lengthRatio - 1.23f) * 10f
            if (m.jawRatio > .87f) penalty += (m.jawRatio - .87f) * 8f
            if (m.jawAngle < 124f) penalty += (124f - m.jawAngle) * .07f
            if (m.foreheadRatio - m.jawRatio > .16f) penalty += (m.foreheadRatio - m.jawRatio - .16f) * 7f
            if (m.jawRatio - m.foreheadRatio > .06f) penalty += (m.jawRatio - m.foreheadRatio - .06f) * 7f
            penalty
        }
        FaceMorphology.SQUARE -> {
            var penalty = 0f
            if (m.jawRatio < .84f) penalty += (.84f - m.jawRatio) * 7f
            if (m.lengthRatio > 1.32f) penalty += (m.lengthRatio - 1.32f) * 6f
            if (m.jawAngle > 126f) penalty += (m.jawAngle - 126f) * .05f
            penalty
        }
        FaceMorphology.OVAL -> {
            var penalty = 0f
            if (m.lengthRatio < 1.23f) penalty += (1.23f - m.lengthRatio) * 8f
            if (m.jawRatio > .86f) penalty += (m.jawRatio - .86f) * 6f
            penalty
        }
        FaceMorphology.RECTANGULAR -> {
            var penalty = 0f
            if (m.lengthRatio < 1.36f) penalty += (1.36f - m.lengthRatio) * 8f
            if (m.jawRatio < .81f) penalty += (.81f - m.jawRatio) * 6f
            penalty
        }
        FaceMorphology.HEART -> {
            var penalty = 0f
            if (m.foreheadRatio - m.jawRatio < .13f) penalty += (.13f - (m.foreheadRatio - m.jawRatio)) * 7f
            if (m.jawRatio > .78f) penalty += (m.jawRatio - .78f) * 6f
            penalty
        }
        FaceMorphology.DIAMOND -> {
            var penalty = 0f
            if (m.foreheadRatio > .89f) penalty += (m.foreheadRatio - .89f) * 6f
            if (m.jawRatio > .78f) penalty += (m.jawRatio - .78f) * 6f
            penalty
        }
        FaceMorphology.TRIANGULAR -> {
            var penalty = 0f
            if (m.jawRatio - m.foreheadRatio < .04f) penalty += (.04f - (m.jawRatio - m.foreheadRatio)) * 7f
            penalty
        }
        FaceMorphology.UNKNOWN -> 0f
    }

    fun classify(m: FaceProportions?): MorphologyResult {
        if (m == null || !m.valid()) return MorphologyResult(FaceMorphology.UNKNOWN, 0f, null)
        val values = floatArrayOf(m.lengthRatio, m.foreheadRatio, m.templeRatio,
            m.jawRatio, m.chinRatio, m.jawAngle)
        val ranked = prototypes.map { prototype ->
            val error = values.indices.sumOf { i ->
                val delta = (values[i] - prototype.values[i]) / tolerance[i]
                (delta * delta * weight[i]).toDouble()
            }.toFloat() / weight.sum()
            val totalError = error + eligibilityPenalty(prototype.shape, m)
            prototype.shape to exp(-totalError.toDouble()).toFloat()
        }.sortedByDescending { it.second }
        val best = ranked[0]; val second = ranked[1]
        val separation = (best.second - second.second) / best.second.coerceAtLeast(.0001f)
        val confidence = (best.second * (.5f + .5f * separation) *
            (1f - m.asymmetry).coerceIn(0f, 1f)).coerceIn(0f, 1f)
        val clear = best.second >= .35f && separation >= .11f && confidence >= .25f
        return MorphologyResult(if (clear) best.first else FaceMorphology.UNKNOWN,
            confidence, m, second.first)
    }
}

/** A bounded window of normalized proportions, checked against its full history. */
internal class StableProportions {
    private val samples = ArrayDeque<Pair<Long, FaceProportions>>()
    private var last = -1L
    var progress = 0f
        private set
    val sampleCount get() = samples.size

    fun reset() { samples.clear(); last = -1L; progress = 0f }

    private fun FaceProportions.vector() = floatArrayOf(
        lengthRatio, foreheadRatio, templeRatio, jawRatio, chinRatio, jawAngle
    )

    fun observe(time: Long, value: FaceProportions): FaceProportions? {
        if (!value.valid()) { reset(); return null }
        if (last >= 0 && (time <= last || time - last > 600L)) reset()
        // Comparing only adjacent frames misses a slow turn or an opening mouth.
        val values = value.vector()
        val limits = floatArrayOf(.06f, .05f, .05f, .05f, .06f, 8f)
        if (samples.any { (_, old) ->
            val oldValues = old.vector()
            values.indices.any { i -> abs(oldValues[i] - values[i]) > limits[i] }
        }) reset()
        last = time
        samples.addLast(time to value)
        while (samples.size > 24 || time - samples.first().first > 1600L) samples.removeFirst()
        val duration = time - samples.first().first
        progress = minOf(duration / 900f, samples.size / 5f).coerceIn(0f, 1f)
        if (duration < 900L || samples.size < 5) return null
        fun median(read: (FaceProportions) -> Float): Float {
            val sorted = samples.map { read(it.second) }.sorted()
            val middle = sorted.size / 2
            return if (sorted.size % 2 == 0) (sorted[middle - 1] + sorted[middle]) / 2f else sorted[middle]
        }
        // Each frame has equal influence, regardless of its distance from the camera.
        val scale = median { it.cheeks }
        val jawRatio = median { it.jawRatio }
        return FaceProportions(
            length = median { it.lengthRatio } * scale,
            forehead = median { it.foreheadRatio } * scale,
            temples = median { it.templeRatio } * scale,
            cheeks = scale, jaw = jawRatio * scale,
            chin = median { it.chinRatio } * jawRatio * scale,
            jawAngle = median { it.jawAngle }, asymmetry = median { it.asymmetry }
        ).takeIf { it.valid() }
    }

    fun supports(shape: FaceMorphology, classifier: (FaceProportions) -> FaceMorphology): Boolean =
        progress >= 1f && shape != FaceMorphology.UNKNOWN && samples.isNotEmpty() &&
            samples.count { classifier(it.second) == shape }.toFloat() / samples.size >= .75f
}
