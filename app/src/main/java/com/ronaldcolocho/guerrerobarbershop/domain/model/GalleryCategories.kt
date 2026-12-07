package com.ronaldcolocho.guerrerobarbershop.domain.model

internal val primaryGalleryCategories = mapOf(
    "hombre" to "Hombre",
    "mis_cortes" to "Barbería",
    "mujer" to "Mujer",
    "ninos" to "Niños",
    "destacados_mundial" to "Destacados",
    "rayas" to "Diseños"
)

internal val additionalGalleryCategories = mapOf("mundial" to "Mundial", "antes_despues" to "Antes/Después")
internal val publishableGalleryCategories = primaryGalleryCategories + additionalGalleryCategories

internal fun User?.canManageGalleryPhotos(): Boolean =
    this != null && role.equals("admin", ignoreCase = true) && status.equals("ACTIVE", ignoreCase = true)
