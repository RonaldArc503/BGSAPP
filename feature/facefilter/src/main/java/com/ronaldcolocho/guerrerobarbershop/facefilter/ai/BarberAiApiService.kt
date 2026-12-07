package com.ronaldcolocho.guerrerobarbershop.facefilter.ai

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

interface BarberAiApiService {
    @POST("api/generar-corte")
    suspend fun generarCorte(
        @Body request: GenerarCorteRequest
    ): Response<GenerarCorteResponse>
}
