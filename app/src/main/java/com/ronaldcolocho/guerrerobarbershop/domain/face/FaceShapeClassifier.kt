package com.ronaldcolocho.guerrerobarbershop.domain.face

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.exp
import kotlin.math.hypot

enum class FaceShape(val label: String) {
    OVAL("Ovalado"), ROUND("Redondo"), SQUARE("Cuadrado"), OBLONG("Alargado"),
    HEART("Corazón"), DIAMOND("Diamante"), UNDETERMINED("Sin forma predominante clara")
}

/** Raw distances use one upright pixel coordinate system and ratios use cheek width. */
data class FaceMeasurements(
    val faceLength: Float,
    val foreheadWidth: Float,
    val cheekboneWidth: Float,
    val jawWidth: Float,
    val jawAngle: Float,
    val chinWidth: Float,
    val templeWidth: Float = 0f,
    val upperJawWidth: Float = 0f,
    val asymmetryScore: Float = 0f
) {
    val lengthToCheek get() = faceLength / cheekboneWidth
    val foreheadToCheek get() = foreheadWidth / cheekboneWidth
    val templeToCheek get() = (templeWidth.takeIf { it > 0f } ?: foreheadWidth) / cheekboneWidth
    val upperJawToCheek get() = (upperJawWidth.takeIf { it > 0f } ?: jawWidth) / cheekboneWidth
    val jawToCheek get() = jawWidth / cheekboneWidth
    val jawToForehead get() = jawWidth / foreheadWidth
    val chinToJaw get() = chinWidth / jawWidth

    fun isValid() = listOf(
        faceLength, foreheadWidth, cheekboneWidth, jawWidth, jawAngle, chinWidth,
        lengthToCheek, foreheadToCheek, templeToCheek, upperJawToCheek,
        jawToCheek, jawToForehead, chinToJaw, asymmetryScore
    ).all { it.isFinite() && it >= 0f } && faceLength > 0f && foreheadWidth > 0f &&
        cheekboneWidth > 0f && jawWidth > 0f && chinWidth > 0f && jawAngle > 0f &&
        lengthToCheek in .9f..2.3f && foreheadToCheek in .55f..1.2f &&
        templeToCheek in .55f..1.25f && upperJawToCheek in .45f..1.2f &&
        jawToCheek in .45f..1.15f && chinToJaw in .20f..1.2f && asymmetryScore <= .5f
}

data class FaceShapeResult(
    val shape: FaceShape,
    val confidence: Float,
    val measurements: FaceMeasurements?,
    val scores: Map<FaceShape, Float>,
    val secondaryShape: FaceShape? = null
)

/**
 * Uses the full outer contour at six height bands. Points are projected onto the
 * top-to-chin axis, so a small roll does not turn horizontal widths into diagonal noise.
 */
class FaceMeasurementsExtractor {
    private data class Point(val x: Float, val y: Float)

    fun extract(face: FaceGeometry): FaceMeasurements? {
        if (face.frameWidth <= 0 || face.frameHeight <= 0 || face.landmarks.size < 455) return null
        val raw = face.landmarks.map { Point(it.x * face.frameWidth, it.y * face.frameHeight) }
        val top = raw[10]
        val chin = raw[152]
        val axisLength = hypot(chin.x - top.x, chin.y - top.y)
        if (axisLength <= .0001f) return null
        val axisX = (chin.x - top.x) / axisLength
        val axisY = (chin.y - top.y) / axisLength
        val perpX = -axisY
        val perpY = axisX

        fun horizontal(index: Int): Float {
            val point = raw[index]
            return (point.x - top.x) * perpX + (point.y - top.y) * perpY
        }
        fun width(a: Int, b: Int): Float = abs(horizontal(a) - horizontal(b))
        fun mean(vararg values: Float) = values.average().toFloat()
        fun max(vararg values: Float) = values.maxOrNull() ?: Float.NaN
        fun angle(a: Int, vertex: Int, b: Int): Float {
            val ax = raw[a].x - raw[vertex].x
            val ay = raw[a].y - raw[vertex].y
            val bx = raw[b].x - raw[vertex].x
            val by = raw[b].y - raw[vertex].y
            val magnitude = hypot(ax, ay) * hypot(bx, by)
            return if (magnitude <= .0001f) Float.NaN else Math.toDegrees(
                acos(((ax * bx + ay * by) / magnitude).coerceIn(-1f, 1f)).toDouble()
            ).toFloat()
        }
        fun pairAsymmetry(a: Int, b: Int): Float {
            val left = abs(horizontal(a))
            val right = abs(horizontal(b))
            return abs(left - right) / (left + right).coerceAtLeast(.0001f)
        }

        val forehead = mean(width(54, 284), width(103, 332), width(67, 297))
        val temple = mean(width(127, 356), width(162, 389))
        val cheek = max(width(234, 454), width(93, 323))
        val upperJaw = mean(width(132, 361), width(58, 288))
        val jaw = width(172, 397)
        val lowerChin = width(149, 378)
        val asymmetry = FaceMeshTopology.measurementPairs
            .map { (left, right) -> pairAsymmetry(left, right) }
            .average().toFloat()

        return FaceMeasurements(
            faceLength = axisLength,
            foreheadWidth = forehead,
            cheekboneWidth = cheek,
            jawWidth = jaw,
            jawAngle = mean(angle(234, 172, 152), angle(454, 397, 152)),
            chinWidth = lowerChin,
            templeWidth = temple,
            upperJawWidth = upperJaw,
            asymmetryScore = asymmetry
        ).takeIf { it.isValid() }
    }
}

/** Multi-band scoring with explicit eligibility penalties to avoid a default ROUND bias. */
class FaceShapeClassifier {
    private data class Prototype(val shape: FaceShape, val ratios: FloatArray)

    private val tolerances = floatArrayOf(.22f, .12f, .12f, .13f, .13f, .16f, 22f)
    private val weights = floatArrayOf(.65f, 1.10f, .85f, 1.05f, 1.30f, .85f, .55f)
    private val prototypes = listOf(
        Prototype(FaceShape.OVAL, floatArrayOf(1.45f, .93f, .93f, .86f, .80f, .72f, 118f)),
        Prototype(FaceShape.ROUND, floatArrayOf(1.18f, .94f, .94f, .88f, .82f, .78f, 130f)),
        Prototype(FaceShape.SQUARE, floatArrayOf(1.22f, .98f, .98f, .96f, .94f, .88f, 105f)),
        Prototype(FaceShape.OBLONG, floatArrayOf(1.68f, .97f, .97f, .96f, .93f, .86f, 112f)),
        Prototype(FaceShape.HEART, floatArrayOf(1.40f, 1.05f, 1.00f, .78f, .68f, .58f, 120f)),
        Prototype(FaceShape.DIAMOND, floatArrayOf(1.45f, .82f, .86f, .82f, .70f, .60f, 118f))
    )

    fun classify(face: FaceGeometry): FaceShapeResult = classify(FaceMeasurementsExtractor().extract(face))

    fun classify(measurements: FaceMeasurements?): FaceShapeResult {
        if (measurements == null || !measurements.isValid()) {
            return FaceShapeResult(FaceShape.UNDETERMINED, 0f, null, emptyMap())
        }
        val values = floatArrayOf(
            measurements.lengthToCheek,
            measurements.foreheadToCheek,
            measurements.templeToCheek,
            measurements.upperJawToCheek,
            measurements.jawToCheek,
            measurements.chinToJaw,
            measurements.jawAngle
        )
        val totalWeight = weights.sum()
        val scores = prototypes.associate { prototype ->
            val featureError = values.indices.sumOf { index ->
                val normalized = (values[index] - prototype.ratios[index]) / tolerances[index]
                (normalized * normalized * weights[index]).toDouble()
            }.toFloat() / totalWeight
            val error = featureError + eligibilityPenalty(prototype.shape, measurements)
            prototype.shape to exp(-error.toDouble()).toFloat()
        }
        val ranked = scores.entries.sortedByDescending { it.value }
        val best = ranked[0]
        val next = ranked[1]
        val separation = ((best.value - next.value) / best.value.coerceAtLeast(.0001f)).coerceIn(0f, 1f)
        val symmetryQuality = (1f - measurements.asymmetryScore * 1.5f).coerceIn(.55f, 1f)
        val confidence = (best.value * (.45f + .55f * separation) * symmetryQuality).coerceIn(0f, 1f)
        val determined = best.value >= .30f && separation >= .12f && confidence >= .22f
        return FaceShapeResult(
            shape = if (determined) best.key else FaceShape.UNDETERMINED,
            confidence = confidence,
            measurements = measurements,
            scores = scores,
            secondaryShape = next.key.takeIf { determined && next.value >= best.value * .72f }
        )
    }

    private fun eligibilityPenalty(shape: FaceShape, m: FaceMeasurements): Float = when (shape) {
        FaceShape.ROUND -> {
            var penalty = 0f
            if (m.lengthToCheek > 1.34f) penalty += 1.4f
            if (m.jawToCheek > .89f) penalty += 1.1f
            if (m.jawToCheek < .75f) penalty += .9f
            if (m.foreheadToCheek < .86f) penalty += .8f
            if (m.foreheadToCheek - m.jawToCheek > .15f) penalty += 1.1f
            penalty
        }
        FaceShape.SQUARE -> if (m.jawToCheek < .86f) 1.2f else 0f
        FaceShape.OBLONG -> if (m.lengthToCheek < 1.48f) 1.5f else 0f
        FaceShape.HEART -> if (m.foreheadToCheek - m.jawToCheek < .14f) 1.3f else 0f
        FaceShape.DIAMOND -> {
            var penalty = 0f
            if (m.foreheadToCheek > .92f) penalty += 1f
            if (m.jawToCheek > .80f) penalty += 1f
            penalty
        }
        FaceShape.OVAL -> if (m.lengthToCheek !in 1.28f..1.60f) .9f else 0f
        FaceShape.UNDETERMINED -> 0f
    }
}
