package com.atzael.proyectosemestralg11.model

import java.time.LocalDate
import java.time.LocalTime

// HU-15: datos del clima ya transformados para la app (independientes del JSON de OpenWeatherMap)

data class ClimaActual(
    val temperatura: Double,
    val sensacion: Double,
    val humedad: Int,
    val descripcion: String,
    val codigo: Int,
    val vientoKmh: Double,
    val rafagaKmh: Double?,
    val lluviaUltimaHoraMm: Double?
)

data class PronosticoDia(
    val fecha: LocalDate,
    val minima: Double,
    val maxima: Double,
    val probabilidadLluvia: Int, // 0..100
    val lluviaMm: Double,
    val vientoMaxKmh: Double,
    val codigo: Int,
    val descripcion: String
)

object TipoAlertaClima {
    const val LLUVIA = "Lluvia"
    const val VIENTO = "Viento fuerte"
    const val TORMENTA = "Tormenta eléctrica"
    const val NIEVE = "Nieve"
}

data class AlertaClima(
    val tipo: String, // TipoAlertaClima
    val fecha: LocalDate,
    val desde: LocalTime,
    val hasta: LocalTime,
    val detalle: String
)

// OT programada en un día con alerta y que todavía se puede reagendar
data class OrdenEnRiesgo(
    val orden: OrdenConDetalle,
    val alertas: List<AlertaClima>
) {
    val esExterior: Boolean get() = orden.equipoUbicacion == UbicacionEquipo.EXTERIOR
}
