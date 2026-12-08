package com.ronaldcolocho.guerrerobarbershop.domain.model

data class GalleryCategory(val id: String, val name: String, val active: Boolean = true)

internal val builtInGalleryCategories = mapOf(
    "hombre" to "Hombre",
    "mis_cortes" to "Barbería",
    "mujer" to "Mujer",
    "ninos" to "Niños",
    "destacados_mundial" to "Destacados",
    "rayas" to "Diseños",
    "mundial" to "Mundial",
    "antes_despues" to "Antes/Después",
    "rizados" to "Rizados"
).map { (id, name) -> GalleryCategory(id, name) }

private val galleryCategoryPattern = Regex("[a-z0-9]+(?:_[a-z0-9]+)*")
internal fun isGalleryCategoryId(id: String) = id != "el_muro" && id.length <= 60 && galleryCategoryPattern.matches(id)

internal fun List<GalleryPhoto>.visibleInGallery(categories: List<GalleryCategory>): List<GalleryPhoto> {
    val hidden = categories.filterNot { it.active }.mapTo(mutableSetOf()) { it.id }
    return filterNot { it.category in hidden }
}

internal fun galleryChoices(photos: List<GalleryPhoto>, categories: List<GalleryCategory>): Map<String, String> {
    val present = photos.visibleInGallery(categories).map { it.category }.distinct().filterNot { it == "el_muro" }
    val names = categories.associate { it.id to it.name }
    return (names.keys + present).filter { it in present }.associateWith { id ->
        names[id] ?: id.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}

internal fun User?.canManageGalleryPhotos(): Boolean =
    this != null && role.equals("admin", ignoreCase = true) && status.equals("ACTIVE", ignoreCase = true)
