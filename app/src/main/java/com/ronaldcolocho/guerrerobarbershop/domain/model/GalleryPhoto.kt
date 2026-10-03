package com.ronaldcolocho.guerrerobarbershop.domain.model

/** Metadata for a public gallery image. The image itself remains in Cloudinary. */
data class GalleryPhoto(
    val id: String,
    val category: String,
    val imageUrl: String,
    val title: String,
    val createdAt: Long = 0L
) {
    /** A stable, compact identifier that can be saved as a user favorite. */
    val favoriteKey: String get() = "$category:$id"
}
