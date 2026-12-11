package com.atzael.proyectosemestralg11.data.remote

// Nota: Gson no usa los valores por defecto de Kotlin, por eso las listas y objetos opcionales son nullables

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
import retrofit2.http.Query

// HU-15: endpoints gratuitos de OpenWeatherMap (https://openweathermap.org/api).
// La API key, las unidades (métrico) y el idioma (español) los agrega OpenWeatherClient en cada petición.
interface OpenWeatherApi {

    // Clima actual: https://openweathermap.org/current
    @GET("data/2.5/weather")
    suspend fun climaActual(
        @Query("lat") lat: Double,
        @Query("lon") lon: Double
    ): ClimaActualDto

    // Pronóstico de 5 días cada 3 horas: https://openweathermap.org/forecast5
    @GET("data/2.5/forecast")
    suspend fun pronostico(
        @Query("lat") lat: Double,
        @Query("lon") lon: Double
    ): PronosticoDto

    // Geocodificación directa (nombre de ciudad -> coordenadas): https://openweathermap.org/api/geocoding-api
    @GET("geo/1.0/direct")
    suspend fun buscarCiudad(
        @Query("q") consulta: String,
        @Query("limit") limite: Int = 1
    ): List<CiudadDto>

    // Geocodificación inversa (coordenadas -> nombre de ciudad)
    @GET("geo/1.0/reverse")
    suspend fun ciudadPorCoordenadas(
        @Query("lat") lat: Double,
        @Query("lon") lon: Double,
        @Query("limit") limite: Int = 1
    ): List<CiudadDto>
}

// ---------- DTOs (respuesta JSON de OpenWeatherMap) ----------

data class CoordenadasDto(
    @SerializedName("lat") val lat: Double,
    @SerializedName("lon") val lon: Double
)

data class CondicionDto(
    @SerializedName("id") val id: Int,               // Código de condición (2xx tormenta, 5xx lluvia, 6xx nieve, 800 despejado...)
    @SerializedName("main") val principal: String,
    @SerializedName("description") val descripcion: String,
    @SerializedName("icon") val icono: String
)

data class MedicionesDto(
    @SerializedName("temp") val temperatura: Double,
    @SerializedName("feels_like") val sensacion: Double,
    @SerializedName("temp_min") val minima: Double,
    @SerializedName("temp_max") val maxima: Double,
    @SerializedName("humidity") val humedad: Int
)

data class VientoDto(
    @SerializedName("speed") val velocidad: Double, // m/s
    @SerializedName("gust") val rafaga: Double? = null, // m/s
    @SerializedName("deg") val direccion: Int? = null
)

data class PrecipitacionDto(
    @SerializedName("1h") val unaHora: Double? = null,  // mm
    @SerializedName("3h") val tresHoras: Double? = null // mm
)

data class ClimaActualDto(
    @SerializedName("coord") val coordenadas: CoordenadasDto? = null,
    @SerializedName("name") val nombre: String? = null,
    @SerializedName("dt") val fecha: Long,      // segundos UNIX (UTC)
    @SerializedName("timezone") val zonaHoraria: Int = 0, // desfase en segundos respecto a UTC
    @SerializedName("weather") val condiciones: List<CondicionDto>? = null,
    @SerializedName("main") val mediciones: MedicionesDto,
    @SerializedName("wind") val viento: VientoDto? = null,
    @SerializedName("rain") val lluvia: PrecipitacionDto? = null,
    @SerializedName("snow") val nieve: PrecipitacionDto? = null
)

data class ItemPronosticoDto(
    @SerializedName("dt") val fecha: Long, // segundos UNIX (UTC)
    @SerializedName("main") val mediciones: MedicionesDto,
    @SerializedName("weather") val condiciones: List<CondicionDto>? = null,
    @SerializedName("wind") val viento: VientoDto? = null,
    @SerializedName("pop") val probabilidad: Double = 0.0, // Probabilidad de precipitación 0..1
    @SerializedName("rain") val lluvia: PrecipitacionDto? = null,
    @SerializedName("snow") val nieve: PrecipitacionDto? = null
)

data class CiudadPronosticoDto(
    @SerializedName("name") val nombre: String? = null,
    @SerializedName("country") val pais: String? = null,
    @SerializedName("timezone") val zonaHoraria: Int = 0
)

data class PronosticoDto(
    @SerializedName("list") val items: List<ItemPronosticoDto>? = null,
    @SerializedName("city") val ciudad: CiudadPronosticoDto? = null
)

data class CiudadDto(
    @SerializedName("name") val nombre: String,
    @SerializedName("local_names") val nombresLocales: Map<String, String>? = null,
    @SerializedName("lat") val lat: Double,
    @SerializedName("lon") val lon: Double,
    @SerializedName("country") val pais: String? = null,
    @SerializedName("state") val region: String? = null
) {
    // Nombre en español si existe, por ejemplo "Valparaíso, Valparaíso, CL"
    val nombreCompleto: String
        get() = listOfNotNull(nombresLocales?.get("es") ?: nombre, region, pais)
            .distinct()
            .joinToString(", ")
}
