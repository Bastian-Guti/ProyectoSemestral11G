package com.atzael.proyectosemestralg11.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.atzael.proyectosemestralg11.data.OrdenTrabajoDao
import com.atzael.proyectosemestralg11.data.remote.OpenWeatherApi
import com.atzael.proyectosemestralg11.model.AlertaClima
import com.atzael.proyectosemestralg11.model.ClimaActual
import com.atzael.proyectosemestralg11.model.OrdenEnRiesgo
import com.atzael.proyectosemestralg11.model.PronosticoDia
import com.atzael.proyectosemestralg11.util.EvaluadorClima
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

data class ClimaUiState(
    val busqueda: String = CIUDAD_POR_DEFECTO,
    val cargando: Boolean = false,
    val error: String? = null,
    val ubicacion: String? = null,
    val actual: ClimaActual? = null,
    val dias: List<PronosticoDia> = emptyList(),
    val alertas: List<AlertaClima> = emptyList(),
    val actualizadoEn: Long? = null
) {
    companion object {
        const val CIUDAD_POR_DEFECTO = "Santiago, CL"
    }
}

// HU-15: alertas de lluvia o viento fuerte a partir del pronóstico de OpenWeatherMap
class ClimaViewModel(
    private val api: OpenWeatherApi,
    ordenDao: OrdenTrabajoDao,
    private val apiKeyConfigurada: Boolean,
    private val reloj: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private val _uiState = MutableStateFlow(ClimaUiState())
    val uiState: StateFlow<ClimaUiState> = _uiState.asStateFlow()

    // OT pendientes o aceptadas programadas en un día con alerta
    val ordenesEnRiesgo: StateFlow<List<OrdenEnRiesgo>> =
        combine(ordenDao.getAllConDetalle(), _uiState) { ordenes, estado ->
            EvaluadorClima.ordenesEnRiesgo(ordenes, estado.alertas)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var consulta: Job? = null

    // Última ubicación consultada, para "Actualizar"
    private var ultimaCoordenada: Pair<Double, Double>? = null

    init {
        buscarCiudad()
    }

    fun onBusquedaChange(texto: String) {
        _uiState.update { it.copy(busqueda = texto) }
    }

    fun buscarCiudad(nombre: String = _uiState.value.busqueda) {
        val texto = nombre.trim()
        if (texto.isEmpty()) {
            _uiState.update { it.copy(error = "Escribe el nombre de una ciudad") }
            return
        }
        ejecutar {
            val ciudad = api.buscarCiudad(texto).firstOrNull()
                ?: throw CiudadNoEncontrada(texto)
            consultarClima(ciudad.lat, ciudad.lon, ciudad.nombreCompleto)
        }
    }

    // Ubicación del dispositivo (la pantalla pide el permiso y la posición una sola vez)
    fun buscarPorCoordenadas(lat: Double, lon: Double) {
        ejecutar {
            val nombre = runCatching { api.ciudadPorCoordenadas(lat, lon).firstOrNull()?.nombreCompleto }
                .getOrNull()
            consultarClima(lat, lon, nombre)
        }
    }

    fun actualizar() {
        val coordenada = ultimaCoordenada
        if (coordenada == null) buscarCiudad()
        else ejecutar { consultarClima(coordenada.first, coordenada.second, _uiState.value.ubicacion) }
    }

    fun ubicacionNoDisponible() {
        _uiState.update { it.copy(error = "No se pudo obtener la ubicación del dispositivo. Revisa el permiso y el GPS.") }
    }

    private suspend fun consultarClima(lat: Double, lon: Double, nombre: String?) = coroutineScope {
        val actualDiferido = async { api.climaActual(lat, lon) }
        val pronosticoDiferido = async { api.pronostico(lat, lon) }
        val actual = actualDiferido.await()
        val pronostico = pronosticoDiferido.await()

        val items = pronostico.items.orEmpty()
        val desfase = pronostico.ciudad?.zonaHoraria ?: actual.zonaHoraria
        ultimaCoordenada = lat to lon

        _uiState.update {
            it.copy(
                cargando = false,
                error = null,
                ubicacion = nombre ?: actual.nombre ?: pronostico.ciudad?.nombre ?: "%.3f, %.3f".format(lat, lon),
                actual = EvaluadorClima.convertirActual(actual),
                dias = EvaluadorClima.resumirPorDia(items, desfase),
                alertas = EvaluadorClima.generarAlertas(items, desfase),
                actualizadoEn = reloj()
            )
        }
    }

    private fun ejecutar(bloque: suspend () -> Unit) {
        if (!apiKeyConfigurada) {
            _uiState.update {
                it.copy(
                    cargando = false,
                    error = "Falta la API key de OpenWeatherMap. Agrega OPENWEATHER_API_KEY=tu_api_key " +
                            "en el archivo local.properties del proyecto y vuelve a compilar."
                )
            }
            return
        }
        consulta?.cancel()
        consulta = viewModelScope.launch {
            _uiState.update { it.copy(cargando = true, error = null) }
            try {
                bloque()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(cargando = false, error = mensajeDeError(e)) }
            }
        }
    }

    private class CiudadNoEncontrada(val nombre: String) : Exception()

    companion object {
        fun mensajeDeError(e: Throwable): String = when (e) {
            is CiudadNoEncontrada -> "No se encontró la ciudad \"${e.nombre}\". Prueba con \"Ciudad, CL\"."
            is HttpException -> when (e.code()) {
                401 -> "La API key de OpenWeatherMap no es válida o aún no se activa (puede tardar hasta 2 horas tras crearla)."
                404 -> "OpenWeatherMap no encontró datos para esa ubicación."
                429 -> "Se superó el límite de consultas de OpenWeatherMap. Intenta de nuevo en un minuto."
                else -> "Error del servicio de clima (código ${e.code()})."
            }
            is IOException -> "Sin conexión a internet. No se pudo consultar el clima."
            else -> "No se pudo obtener el clima: ${e.message ?: e::class.simpleName}"
        }
    }
}
