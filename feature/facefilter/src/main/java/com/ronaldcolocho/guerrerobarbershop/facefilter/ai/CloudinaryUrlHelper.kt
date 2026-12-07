package com.ronaldcolocho.guerrerobarbershop.facefilter.ai

/**
 * Utilidad centralizada para optimizar URLs de entrega de imágenes servidas por Cloudinary.
 *
 * Aplica las transformaciones en la CDN de Cloudinary:
 * - f_auto: Negociación automática de formato (sirve WebP/AVIF en Android nativo).
 * - q_auto: Compresión perceptual inteligente (mantiene la nitidez en degradados y cabello sin desperdiciar ancho de banda).
 * - c_limit,w_X: Escala hacia abajo sólo si la imagen supera el ancho dado, previniendo descargar fotos de 48MP en móvil.
 */
object CloudinaryUrlHelper {

    const val DEFAULT_MAX_WIDTH = 1080
    const val HIGH_RES_MAX_WIDTH = 1440
    const val THUMBNAIL_MAX_WIDTH = 600

    private const val UPLOAD_MARKER = "/image/upload/"

    /**
     * Retorna la URL optimizada para Cloudinary inyectando f_auto, q_auto y limitación de tamaño.
     * Si la URL es nula, vacía, de otro proveedor o ya está optimizada, se maneja de forma segura e idempotente.
     */
    fun optimize(
        url: String?,
        maxWidth: Int = DEFAULT_MAX_WIDTH,
        quality: String = "auto"
    ): String {
        if (url.isNullOrBlank()) return ""
        if (!url.contains("cloudinary.com") || !url.contains(UPLOAD_MARKER)) {
            return url
        }

        // Evitar duplicar transformaciones si ya incluye f_auto o q_auto
        if (url.contains("/image/upload/f_auto") ||
            url.contains("/image/upload/q_auto") ||
            url.contains("f_auto,q_auto") ||
            url.contains("q_auto,f_auto")
        ) {
            return url
        }

        val transformation = if (maxWidth > 0) {
            "f_auto,q_$quality,w_$maxWidth,c_limit"
        } else {
            "f_auto,q_$quality"
        }

        return url.replace(UPLOAD_MARKER, "$UPLOAD_MARKER$transformation/")
    }

    /**
     * Remueve transformaciones dinámicas de la URL de Cloudinary si alguna vez se requiere
     * la URL máster/original sin modificaciones.
     */
    /**
     * Remueve transformaciones dinámicas de la URL de Cloudinary si alguna vez se requiere
     * la URL máster/original sin modificaciones.
     */
    fun rawUrl(url: String?): String {
        if (url.isNullOrBlank()) return ""
        if (!url.contains("cloudinary.com") || !url.contains(UPLOAD_MARKER)) {
            return url
        }
        val regex = Regex("/image/upload/(?:[^/]+,)+[^/]+/")
        return url.replace(regex, UPLOAD_MARKER)
    }

    /**
     * Extrae el public_id de una imagen a partir de su URL de Cloudinary.
     * Soporta transformaciones dinámicas, versiones (v12345/) y carpetas anidadas.
     * Retorna null si la URL no es válida o no pertenece a Cloudinary.
     */
    fun extractPublicId(url: String?): String? {
        if (url.isNullOrBlank() || !url.contains("cloudinary.com")) return null
        val cleanUrl = url.substringBefore('?').substringBefore('#')
        val markerIndex = cleanUrl.indexOf(UPLOAD_MARKER)
        if (markerIndex == -1) return null

        val afterMarker = cleanUrl.substring(markerIndex + UPLOAD_MARKER.length)
        val parts = afterMarker.split('/')
        if (parts.isEmpty()) return null

        var startIndex = 0
        for (i in parts.indices) {
            val part = parts[i]
            val isVersion = part.matches(Regex("^v\\d+$"))
            if (isVersion) {
                startIndex = i + 1
                break
            }
            val isTransformation = part.contains(',') ||
                part.matches(Regex("^[a-z]{1,2}_[a-zA-Z0-9_.-]+$"))
            if (!isTransformation) {
                startIndex = i
                break
            }
        }

        if (startIndex >= parts.size) return null

        val fullPathWithExt = parts.subList(startIndex, parts.size).joinToString("/")
        val lastDot = fullPathWithExt.lastIndexOf('.')
        val publicId = if (lastDot != -1) fullPathWithExt.substring(0, lastDot) else fullPathWithExt

        return publicId.takeIf { it.isNotBlank() }
    }
}
