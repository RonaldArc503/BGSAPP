package com.ronaldcolocho.guerrerobarbershop.data.repository

import android.content.Context
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryPhoto
import com.ronaldcolocho.guerrerobarbershop.facefilter.ai.CloudinaryUrlHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

fun galleryImageUrl(imageUrl: String, maxWidth: Int = CloudinaryUrlHelper.THUMBNAIL_MAX_WIDTH): String =
    if (imageUrl.startsWith("https://res.cloudinary.com/drz8epbgr/")) imageUrl
    else CloudinaryUrlHelper.optimize(imageUrl, maxWidth)

/** Cards and preloads use identical URLs and decode sizes to share Coil's memory/disk entries. */
fun galleryThumbnailRequest(context: Context, imageUrl: String): ImageRequest =
    ImageRequest.Builder(context)
        .data(galleryImageUrl(imageUrl))
        .size(540, 768)
        .scale(Scale.FILL)
        .precision(Precision.INEXACT)
        .crossfade(140)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
        .build()

@Singleton
class GalleryImagePreloader @Inject constructor(@ApplicationContext private val context: Context) {
    // Survives navigation. A new viewport replaces queued work without restarting active downloads.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val pendingUrls = ArrayDeque<String>()
    private val inFlight = mutableSetOf<String>()
    private var workers = 0
    private var requestedUrls = emptyList<String>()

    fun prefetch(photos: List<GalleryPhoto>) {
        val urls = photos.asSequence().map { it.imageUrl }.distinct().take(WINDOW_SIZE).toList()
        if (urls == requestedUrls && workers > 0) return
        requestedUrls = urls
        pendingUrls.clear()
        pendingUrls.addAll(urls.filterNot(inFlight::contains))
        while (workers < 2 && pendingUrls.isNotEmpty()) {
            workers++
            scope.launch {
                try {
                    while (pendingUrls.isNotEmpty()) {
                        val url = pendingUrls.removeFirst()
                        inFlight.add(url)
                        try {
                            context.imageLoader.execute(galleryThumbnailRequest(context, url))
                        } finally {
                            inFlight.remove(url)
                        }
                    }
                } finally {
                    workers--
                }
            }
        }
    }

    companion object {
        const val WINDOW_SIZE = 18
    }
}
