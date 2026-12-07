package com.ronaldcolocho.guerrerobarbershop.domain.model

/** Metadata for a public gallery image. The image itself remains in Cloudinary. */
data class GalleryPhoto(
    val id: String,
    val category: String,
    val imageUrl: String,
    val title: String,
    val createdAt: Long = 0L
) {
    internal val isPublishedCatalogPhoto: Boolean get() = id.startsWith(PUBLISHED_GALLERY_PHOTO_PREFIX)

    /** A stable, compact identifier that can be saved as a user favorite. */
    val favoriteKey: String
        get() {
            // The original upload folder keeps existing favorites valid after a category change.
            val uploadCategory = if (isPublishedCatalogPhoto) {
                imageUrl.substringAfter("/guerrero/galeria/", "").substringBefore("/")
                    .takeIf { it in publishableGalleryCategories }
            } else null
            return "${uploadCategory ?: category}:$id"
        }
}

internal const val PUBLISHED_GALLERY_PHOTO_PREFIX = "gb_"
