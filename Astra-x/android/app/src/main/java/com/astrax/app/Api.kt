package com.astrax.app

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST

// Emulator-only development address. Replace with your deployed HTTPS backend for release.
private const val BASE_URL = "http://10.0.2.2:8000/"

data class ChatRequest(val message: String, val mode: String)
data class ChatResponse(val reply: String)

interface AstraService {
    @POST("v1/chat")
    suspend fun chat(@Body request: ChatRequest): ChatResponse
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
