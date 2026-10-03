package com.ronaldcolocho.guerrerobarbershop.facefilter

/** Face measurements and classification for the local haircut recommendation flow. */
internal class LiveMorphologyEstimator {
    private val extractor = FaceProportionsExtractor()
    private val classifier = FaceProportionsClassifier()

    fun measure(points: List<TrackedLandmark>, aspect: Float): FaceProportions? =
        extractor.extract(points, aspect)

    fun classify(measurements: FaceProportions?): MorphologyResult = classifier.classify(measurements)

    fun estimate(points: List<TrackedLandmark>, aspect: Float = 1f): StyleSuggestion {
        return suggestion(classify(measure(points, aspect)).shape)
    }
    companion object {
        fun suggestion(shape:FaceMorphology):StyleSuggestion = StyleSuggestion(
            if(shape==FaceMorphology.UNKNOWN) "Encuadrando rostro" else "Proporción estimada: ${shape.label.lowercase()}",
            when(shape) {
                FaceMorphology.ROUND -> "Quiff o Pompadour aportan altura y laterales más limpios."
                FaceMorphology.RECTANGULAR -> "Crop o peinado lateral aportan textura sin demasiada altura."
                FaceMorphology.SQUARE -> "Textura y rizos pueden suavizar el contorno."
                FaceMorphology.TRIANGULAR -> "Volumen superior para equilibrar una mandíbula ancha."
                FaceMorphology.HEART -> "Un flequillo ligero y volumen lateral equilibran frente y mentón."
                FaceMorphology.DIAMOND -> "Peinado lateral y volumen en las sienes para equilibrar los pómulos."
                FaceMorphology.OVAL -> "Prueba volumen moderado, textura o un corte corto."
                FaceMorphology.UNKNOWN -> "Mira al frente unos segundos para recibir sugerencias."
            },shape)
    }
}
