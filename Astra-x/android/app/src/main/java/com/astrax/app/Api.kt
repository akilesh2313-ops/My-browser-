package com.astrax.app

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST

// Emulator-only development address. A deployed HTTPS backend is required on a physical phone.
private const val BASE_URL = "http://10.0.2.2:8000/"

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
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(AstraService::class.java)
    }
}
