package com.ronaldcolocho.guerrerobarbershop.facefilter.ai

import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object BarberAiClient {
    const val DEFAULT_BASE_URL = "https://microservicio-render.onrender.com/"

    @Volatile
    var customBaseUrl: String? = null

    val baseUrl: String
        get() = customBaseUrl?.takeIf { it.isNotBlank() } ?: DEFAULT_BASE_URL

    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.NONE
        }
        OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(90, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .retryOnConnectionFailure(true)
            .build()
    }

    val apiService: BarberAiApiService by lazy {
        buildRetrofit(baseUrl).create(BarberAiApiService::class.java)
    }

    fun getService(overrideUrl: String? = null): BarberAiApiService {
        val target = overrideUrl?.takeIf { it.isNotBlank() } ?: baseUrl
        return buildRetrofit(target).create(BarberAiApiService::class.java)
    }

    private fun buildRetrofit(url: String): Retrofit {
        val normalized = if (url.endsWith("/")) url else "$url/"
        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }
}
