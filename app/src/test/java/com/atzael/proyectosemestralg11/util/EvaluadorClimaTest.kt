package com.atzael.proyectosemestralg11.util

import com.atzael.proyectosemestralg11.data.remote.CondicionDto
import com.atzael.proyectosemestralg11.data.remote.ItemPronosticoDto
import com.atzael.proyectosemestralg11.data.remote.MedicionesDto
import com.atzael.proyectosemestralg11.data.remote.PrecipitacionDto
import com.atzael.proyectosemestralg11.data.remote.PronosticoDto
import com.atzael.proyectosemestralg11.data.remote.VientoDto
import com.atzael.proyectosemestralg11.model.EstadoOrden
import com.atzael.proyectosemestralg11.model.OrdenConDetalle
import com.atzael.proyectosemestralg11.model.OrdenTrabajo
import com.atzael.proyectosemestralg11.model.TipoAlertaClima
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

class EvaluadorClimaTest {

    private val chile = -3 * 3600 // UTC-3
    private val dia = LocalDate.of(2026, 12, 15)

    // Segundos UNIX de una hora local (UTC-3) del día de prueba
    private fun hora(h: Int, fecha: LocalDate = dia): Long =
        fecha.atTime(h, 0).toEpochSecond(ZoneOffset.ofTotalSeconds(chile))

    private fun item(
        h: Int,
        codigo: Int = 800,
        pop: Double = 0.0,
        lluvia: Double? = null,
        vientoMs: Double = 2.0,
        rafagaMs: Double? = null,
        fecha: LocalDate = dia
    ) = ItemPronosticoDto(
        fecha = hora(h, fecha),
        mediciones = MedicionesDto(20.0, 20.0, 15.0, 25.0, 50),
        condiciones = listOf(CondicionDto(codigo, "x", "descripción", "01d")),
        viento = VientoDto(vientoMs, rafagaMs),
        probabilidad = pop,
        lluvia = lluvia?.let { PrecipitacionDto(tresHoras = it) }
    )

    @Test
    fun `cielo despejado no genera alertas`() {
        val alertas = EvaluadorClima.generarAlertas(listOf(item(9), item(12), item(15)), chile)
        assertTrue(alertas.isEmpty())
    }

    @Test
    fun `lluvia probable genera una alerta por dia con rango horario`() {
        val items = listOf(
            item(9),
            item(12, codigo = 501, pop = 0.8, lluvia = 3.0),
            item(15, codigo = 500, pop = 0.6, lluvia = 1.0)
        )

        val alertas = EvaluadorClima.generarAlertas(items, chile)

        assertEquals(1, alertas.size)
        assertEquals(TipoAlertaClima.LLUVIA, alertas[0].tipo)
        assertEquals(dia, alertas[0].fecha)
        assertEquals(LocalTime.of(12, 0), alertas[0].desde)
        assertEquals(LocalTime.of(18, 0), alertas[0].hasta)
        assertEquals("4.0 mm acumulados, probabilidad 80 %", alertas[0].detalle)
    }

    @Test
    fun `llovizna poco probable no alerta`() {
        val alertas = EvaluadorClima.generarAlertas(listOf(item(12, codigo = 500, pop = 0.3, lluvia = 0.2)), chile)
        assertTrue(alertas.isEmpty())
    }

    @Test
    fun `viento fuerte o rafagas generan alerta de viento`() {
        // 12 m/s = 43 km/h (sostenido) y 18 m/s = 65 km/h (ráfaga)
        assertEquals(setOf(TipoAlertaClima.VIENTO), EvaluadorClima.tiposDeAlerta(item(12, vientoMs = 12.0)))
        assertEquals(setOf(TipoAlertaClima.VIENTO), EvaluadorClima.tiposDeAlerta(item(12, vientoMs = 5.0, rafagaMs = 18.0)))
        assertTrue(EvaluadorClima.tiposDeAlerta(item(12, vientoMs = 8.0, rafagaMs = 12.0)).isEmpty())
    }

    @Test
    fun `tormenta electrica siempre alerta`() {
        assertTrue(TipoAlertaClima.TORMENTA in EvaluadorClima.tiposDeAlerta(item(18, codigo = 211)))
    }

    @Test
    fun `resume el pronostico por dia en hora local`() {
        val manana = dia.plusDays(1)
        val items = listOf(
            item(0), item(12, codigo = 500, pop = 0.4, lluvia = 1.5, vientoMs = 10.0),
            item(21), item(9, fecha = manana)
        )

        val dias = EvaluadorClima.resumirPorDia(items, chile)

        assertEquals(listOf(dia, manana), dias.map { it.fecha })
        assertEquals(40, dias[0].probabilidadLluvia)
        assertEquals(1.5, dias[0].lluviaMm, 0.001)
        assertEquals(36.0, dias[0].vientoMaxKmh, 0.001)
        assertEquals(500, dias[0].codigo) // el bloque más cercano al mediodía
    }

    @Test
    fun `marca solo las OT pendientes o aceptadas del dia con alerta, exteriores primero`() {
        val alertas = EvaluadorClima.generarAlertas(listOf(item(12, vientoMs = 15.0)), chile)
        val visita = dia.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val otroDia = dia.plusDays(2).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

        val ordenes = listOf(
            orden(1, visita, EstadoOrden.PENDIENTE, "Interior"),
            orden(2, visita, EstadoOrden.ACEPTADA, "Exterior"),
            orden(3, visita, EstadoOrden.FINALIZADA, "Exterior"),
            orden(4, otroDia, EstadoOrden.PENDIENTE, "Exterior")
        )

        val riesgo = EvaluadorClima.ordenesEnRiesgo(ordenes, alertas)

        assertEquals(listOf(2, 1), riesgo.map { it.orden.orden.id })
    }

    @Test
    fun `parsea el JSON real de OpenWeatherMap aunque falten campos opcionales`() {
        val json = """
            {"cod":"200","list":[
              {"dt":1765810800,"main":{"temp":14.2,"feels_like":13.5,"temp_min":13.1,"temp_max":14.2,"humidity":82},
               "weather":[{"id":502,"main":"Rain","description":"lluvia de gran intensidad","icon":"10d"}],
               "wind":{"speed":13.4,"deg":350,"gust":19.8},"pop":1,"rain":{"3h":7.42},"dt_txt":"2025-12-15 15:00:00"},
              {"dt":1765821600,"main":{"temp":15,"feels_like":14,"temp_min":15,"temp_max":15,"humidity":70},
               "weather":[{"id":800,"main":"Clear","description":"cielo claro","icon":"01d"}],
               "wind":{"speed":3.1},"pop":0}
            ],"city":{"name":"Santiago","country":"CL","timezone":-10800}}
        """.trimIndent()

        val pronostico = Gson().fromJson(json, PronosticoDto::class.java)
        val items = pronostico.items.orEmpty()
        val alertas = EvaluadorClima.generarAlertas(items, pronostico.ciudad!!.zonaHoraria)

        assertEquals(2, items.size)
        assertEquals(7.42, items[0].lluvia!!.tresHoras!!, 0.001)
        assertEquals(setOf(TipoAlertaClima.LLUVIA, TipoAlertaClima.VIENTO), alertas.map { it.tipo }.toSet())
    }

    private fun orden(id: Int, fechaVisita: Long, estado: String, ubicacion: String) = OrdenConDetalle(
        orden = OrdenTrabajo(
            id = id, clienteId = 1, localId = 1, equipoId = 1,
            tipo = "Mantención preventiva", prioridad = "Media", tecnicoRut = "11111111-1",
            fechaVisita = fechaVisita, estado = estado, creadaPor = "99999999-9"
        ),
        clienteNombre = "Cliente", localNombre = "Local", equipoNombre = "Split",
        equipoUbicacion = ubicacion, tecnicoNombre = "Tec", slaHoras = 2
    )
}
