package com.astrax.app

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST

// Supplied by Gradle property ASTRA_API_BASE_URL; never place the provider API key in this app.
private val BASE_URL = BuildConfig.ASTRA_API_BASE_URL

data class ChatTurn(val role: String, val content: String)
data class ChatRequest(
    val message: String,
    val mode: String,
    val images: List<String> = emptyList(),
    val history: List<ChatTurn> = emptyList()
)
data class ChatResponse(val reply: String)
data class ImageRequest(val prompt: String, val size: String = "1024x1024")
data class ImageResponse(val image_base64: String, val mime_type: String = "image/png")

interface AstraService {
    @POST("v1/chat")
    suspend fun chat(@Body request: ChatRequest): ChatResponse

    @POST("v1/images/generate")
    suspend fun generateImage(@Body request: ImageRequest): ImageResponse
}

object AstraApi {
    val service: AstraService by lazy {
        val httpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .callTimeout(150, TimeUnit.SECONDS)
            .build()
        Retrofit.Builder()
            .client(httpClient)
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(AstraService::class.java)
    }
}
