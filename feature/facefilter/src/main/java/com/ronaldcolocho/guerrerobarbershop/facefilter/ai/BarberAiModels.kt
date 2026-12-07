package com.ronaldcolocho.guerrerobarbershop.facefilter.ai

import android.graphics.Bitmap
import com.google.gson.annotations.SerializedName
import com.ronaldcolocho.guerrerobarbershop.facefilter.HaircutPhoto

data class GenerarCorteRequest(
    @SerializedName("imageUrl")
    val imageUrl: String,

    @SerializedName("corteId")
    val corteId: String,

    @SerializedName("tipoRostro")
    val tipoRostro: String? = null,

    @SerializedName("maskUrl")
    val maskUrl: String? = null
)

data class GenerarCorteResponse(
    @SerializedName("success")
    val success: Boolean = false,

    @SerializedName("resultadoUrl")
    val resultadoUrl: String? = null,

    @SerializedName("error")
    val error: String? = null,

    @SerializedName("corteId")
    val corteId: String? = null,

    @SerializedName("promptUsado")
    val promptUsado: String? = null,

    @SerializedName("requestId")
    val requestId: String? = null
)

/**
 * Estados del flujo de prueba virtual con IA
 */
sealed interface AiTryOnState {
    object Idle : AiTryOnState

    data class UploadingPhoto(
        val corte: HaircutPhoto
    ) : AiTryOnState

    data class GeneratingWithAi(
        val corte: HaircutPhoto,
        val uploadedImageUrl: String
    ) : AiTryOnState

    data class Success(
        val corte: HaircutPhoto,
        val originalBitmap: Bitmap?,
        val originalUrl: String?,
        val resultadoUrl: String
    ) : AiTryOnState

    data class Error(
        val corte: HaircutPhoto,
        val message: String
    ) : AiTryOnState
}
