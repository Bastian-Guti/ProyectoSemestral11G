package com.atzael.proyectosemestralg11.util

import com.atzael.proyectosemestralg11.data.remote.ClimaActualDto
import com.atzael.proyectosemestralg11.data.remote.ItemPronosticoDto
import com.atzael.proyectosemestralg11.model.AlertaClima
import com.atzael.proyectosemestralg11.model.ClimaActual
import com.atzael.proyectosemestralg11.model.EstadoOrden
import com.atzael.proyectosemestralg11.model.OrdenConDetalle
import com.atzael.proyectosemestralg11.model.OrdenEnRiesgo
import com.atzael.proyectosemestralg11.model.PronosticoDia
import com.atzael.proyectosemestralg11.model.TipoAlertaClima
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.roundToInt

// HU-15: convierte la respuesta de OpenWeatherMap en pronóstico diario y alertas de lluvia o viento fuerte
object EvaluadorClima {

    // Umbrales de alerta
    const val VIENTO_FUERTE_KMH = 40.0     // Viento sostenido (Beaufort 6, "viento fuerte")
    const val RAFAGA_FUERTE_KMH = 60.0     // Ráfagas
    const val PROBABILIDAD_LLUVIA = 0.5    // 50 % de probabilidad o más
    const val LLUVIA_MINIMA_MM = 0.5       // mm en el bloque de 3 horas

    private const val HORAS_BLOQUE = 3L

    fun msAKmh(ms: Double): Double = ms * 3.6

    private fun Double.unDecimal(): String = String.format(Locale.US, "%.1f", this)

    fun convertirActual(dto: ClimaActualDto): ClimaActual {
        val condicion = dto.condiciones?.firstOrNull()
        return ClimaActual(
            temperatura = dto.mediciones.temperatura,
            sensacion = dto.mediciones.sensacion,
            humedad = dto.mediciones.humedad,
            descripcion = condicion?.descripcion?.capitalizar() ?: "Sin datos",
            codigo = condicion?.id ?: 0,
            vientoKmh = msAKmh(dto.viento?.velocidad ?: 0.0),
            rafagaKmh = dto.viento?.rafaga?.let(::msAKmh),
            lluviaUltimaHoraMm = dto.lluvia?.unaHora
        )
    }

    private fun fechaLocal(segundosUtc: Long, zona: ZoneOffset): LocalDateTime =
        LocalDateTime.ofInstant(Instant.ofEpochSecond(segundosUtc), zona)

    // Agrupa los bloques de 3 horas por día (en la hora local de la ciudad consultada)
    fun resumirPorDia(items: List<ItemPronosticoDto>, desfaseSegundos: Int): List<PronosticoDia> {
        val zona = ZoneOffset.ofTotalSeconds(desfaseSegundos)
        return items
            .groupBy { fechaLocal(it.fecha, zona).toLocalDate() }
            .toSortedMap()
            .map { (fecha, bloques) ->
                // La condición representativa es la más cercana al mediodía
                val representativo = bloques.minBy { kotlin.math.abs(fechaLocal(it.fecha, zona).hour - 13) }
                val condicion = representativo.condiciones?.firstOrNull()
                PronosticoDia(
                    fecha = fecha,
                    minima = bloques.minOf { it.mediciones.minima },
                    maxima = bloques.maxOf { it.mediciones.maxima },
                    probabilidadLluvia = (bloques.maxOf { it.probabilidad } * 100).roundToInt(),
                    lluviaMm = bloques.sumOf { it.lluvia?.tresHoras ?: 0.0 },
                    vientoMaxKmh = bloques.maxOf { msAKmh(it.viento?.velocidad ?: 0.0) },
                    codigo = condicion?.id ?: 0,
                    descripcion = condicion?.descripcion?.capitalizar() ?: "Sin datos"
                )
            }
    }

    // Tipos de alerta que dispara un bloque de 3 horas
    fun tiposDeAlerta(item: ItemPronosticoDto): Set<String> {
        val tipos = mutableSetOf<String>()
        val codigos = item.condiciones.orEmpty().map { it.id }
        val viento = msAKmh(item.viento?.velocidad ?: 0.0)
        val rafaga = item.viento?.rafaga?.let(::msAKmh) ?: 0.0
        val lluviaMm = item.lluvia?.tresHoras ?: 0.0

        if (codigos.any { it in 200..299 }) tipos += TipoAlertaClima.TORMENTA
        val llueve = codigos.any { it in 300..599 } || lluviaMm > 0.0
        if (llueve && item.probabilidad >= PROBABILIDAD_LLUVIA && lluviaMm >= LLUVIA_MINIMA_MM) {
            tipos += TipoAlertaClima.LLUVIA
        }
        if (codigos.any { it in 600..699 } && item.probabilidad >= PROBABILIDAD_LLUVIA) tipos += TipoAlertaClima.NIEVE
        if (viento >= VIENTO_FUERTE_KMH || rafaga >= RAFAGA_FUERTE_KMH) tipos += TipoAlertaClima.VIENTO
        return tipos
    }

    // Una alerta por día y tipo, con el rango horario y el valor máximo esperado
    fun generarAlertas(items: List<ItemPronosticoDto>, desfaseSegundos: Int): List<AlertaClima> {
        val zona = ZoneOffset.ofTotalSeconds(desfaseSegundos)
        return items
            .flatMap { item -> tiposDeAlerta(item).map { tipo -> tipo to item } }
            .groupBy { (tipo, item) -> fechaLocal(item.fecha, zona).toLocalDate() to tipo }
            .map { (clave, pares) ->
                val (fecha, tipo) = clave
                val bloques = pares.map { it.second }.sortedBy { it.fecha }
                val inicio = fechaLocal(bloques.first().fecha, zona)
                val fin = fechaLocal(bloques.last().fecha, zona).plusHours(HORAS_BLOQUE)
                AlertaClima(
                    tipo = tipo,
                    fecha = fecha,
                    desde = inicio.toLocalTime(),
                    hasta = if (fin.toLocalDate() != fecha) LocalTime.of(23, 59) else fin.toLocalTime(),
                    detalle = detalle(tipo, bloques)
                )
            }
            .sortedWith(compareBy({ it.fecha }, { it.desde }))
    }

    private fun detalle(tipo: String, bloques: List<ItemPronosticoDto>): String = when (tipo) {
        TipoAlertaClima.LLUVIA -> {
            val mm = bloques.sumOf { it.lluvia?.tresHoras ?: 0.0 }
            val prob = (bloques.maxOf { it.probabilidad } * 100).roundToInt()
            "${mm.unDecimal()} mm acumulados, probabilidad $prob %"
        }
        TipoAlertaClima.VIENTO -> {
            val viento = bloques.maxOf { msAKmh(it.viento?.velocidad ?: 0.0) }
            val rafaga = bloques.mapNotNull { it.viento?.rafaga }.maxOrNull()?.let(::msAKmh)
            "Viento hasta ${viento.roundToInt()} km/h" +
                    (rafaga?.let { ", ráfagas de ${it.roundToInt()} km/h" } ?: "")
        }
        TipoAlertaClima.NIEVE -> {
            val mm = bloques.sumOf { it.nieve?.tresHoras ?: 0.0 }
            "${mm.unDecimal()} mm de nieve"
        }
        else -> bloques.firstNotNullOfOrNull { it.condiciones?.firstOrNull()?.descripcion }?.capitalizar()
            ?: "Tormenta eléctrica"
    }

    // Cruza las alertas con las OT que todavía no se atienden.
    // fechaVisita se guarda a medianoche UTC (DatePicker), por eso se compara la fecha en UTC.
    fun ordenesEnRiesgo(ordenes: List<OrdenConDetalle>, alertas: List<AlertaClima>): List<OrdenEnRiesgo> {
        if (alertas.isEmpty()) return emptyList()
        val alertasPorDia = alertas.groupBy { it.fecha }
        val estadosActivos = setOf(EstadoOrden.PENDIENTE, EstadoOrden.ACEPTADA)
        return ordenes
            .filter { it.orden.estado in estadosActivos }
            .mapNotNull { orden ->
                val fecha = Instant.ofEpochMilli(orden.orden.fechaVisita).atZone(ZoneOffset.UTC).toLocalDate()
                alertasPorDia[fecha]?.let { OrdenEnRiesgo(orden, it) }
            }
            // Primero las de equipos en exterior, que son las más afectadas
            .sortedWith(compareBy({ !it.esExterior }, { it.orden.orden.fechaVisita }))
    }

    private fun String.capitalizar(): String =
        replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.forLanguageTag("es")) else it.toString() }
}

// Emoji según el código de condición de OpenWeatherMap (https://openweathermap.org/weather-conditions)
fun iconoClima(codigo: Int): String = when (codigo) {
    in 200..299 -> "⛈️"
    in 300..399 -> "🌦️"
    in 500..599 -> "🌧️"
    in 600..699 -> "❄️"
    in 700..799 -> "🌫️"
    800 -> "☀️"
    801, 802 -> "⛅"
    in 803..804 -> "☁️"
    else -> "🌡️"
}

fun LocalDate.nombreDia(hoy: LocalDate = LocalDate.now()): String = when (this) {
    hoy -> "Hoy"
    hoy.plusDays(1) -> "Mañana"
    else -> dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.forLanguageTag("es"))
        .replaceFirstChar { it.titlecase(Locale.forLanguageTag("es")) } +
            " " + this.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM"))
}
