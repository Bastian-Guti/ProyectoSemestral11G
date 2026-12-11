package com.atzael.proyectosemestralg11.data.remote

import com.atzael.proyectosemestralg11.BuildConfig
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object OpenWeatherClient {
    const val BASE_URL = "https://api.openweathermap.org/"

    // Se configura en local.properties con la línea: OPENWEATHER_API_KEY=tu_api_key
    val apiKey: String get() = BuildConfig.OPENWEATHER_API_KEY

    val apiKeyConfigurada: Boolean get() = apiKey.isNotBlank()

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val original = chain.request()
            // Parámetros comunes a todas las peticiones
            val url = original.url().newBuilder()
                .addQueryParameter("appid", apiKey)
                .addQueryParameter("units", "metric")
                .addQueryParameter("lang", "es")
                .build()
            chain.proceed(original.newBuilder().url(url).build())
        }
        .build()

    val api: OpenWeatherApi by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(OpenWeatherApi::class.java)
    }
}
