package com.atzael.proyectosemestralg11.view

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.atzael.proyectosemestralg11.model.AlertaClima
import com.atzael.proyectosemestralg11.model.ClimaActual
import com.atzael.proyectosemestralg11.model.OrdenEnRiesgo
import com.atzael.proyectosemestralg11.model.PronosticoDia
import com.atzael.proyectosemestralg11.util.EvaluadorClima
import com.atzael.proyectosemestralg11.util.Ubicacion
import com.atzael.proyectosemestralg11.util.formatearFecha
import com.atzael.proyectosemestralg11.util.formatearFechaHora
import com.atzael.proyectosemestralg11.util.iconoClima
import com.atzael.proyectosemestralg11.util.nombreDia
import com.atzael.proyectosemestralg11.view.components.BarraSuperior
import com.atzael.proyectosemestralg11.viewmodel.ClimaViewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// HU-15: pronóstico de OpenWeatherMap con alertas de lluvia o viento fuerte y las OT afectadas
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertasClimaScreen(
    viewModel: ClimaViewModel,
    onBack: () -> Unit,
    onLogout: (() -> Unit)? = null,
    onOrdenClick: (Int) -> Unit = {}
) {
    val estado by viewModel.uiState.collectAsState()
    val ordenesEnRiesgo by viewModel.ordenesEnRiesgo.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    var obteniendoUbicacion by remember { mutableStateOf(false) }

    // Se pide la ubicación una sola vez, solo cuando el usuario toca el botón
    fun usarUbicacion(conPermiso: Boolean) {
        if (!conPermiso) {
            viewModel.ubicacionNoDisponible()
            return
        }
        obteniendoUbicacion = true
        scope.launch {
            val posicion = Ubicacion.obtenerUnaVez(context)
            obteniendoUbicacion = false
            if (posicion != null) viewModel.buscarPorCoordenadas(posicion.first, posicion.second)
            else viewModel.ubicacionNoDisponible()
        }
    }

    val permisoUbicacion = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { resultado -> usarUbicacion(resultado.values.any { it }) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            BarraSuperior(
                titulo = "Alertas de clima",
                onBack = onBack,
                onLogout = onLogout,
                acciones = {
                    IconButton(onClick = viewModel::actualizar, enabled = !estado.cargando) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Actualizar",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ---------- Búsqueda ----------
            item {
                OutlinedTextField(
                    value = estado.busqueda,
                    onValueChange = viewModel::onBusquedaChange,
                    label = { Text("Ciudad (ej: Concepción, CL)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        focusManager.clearFocus()
                        viewModel.buscarCiudad()
                    }),
                    trailingIcon = {
                        IconButton(onClick = {
                            focusManager.clearFocus()
                            viewModel.buscarCiudad()
                        }) {
                            Icon(Icons.Default.Search, contentDescription = "Buscar")
                        }
                    }
                )
            }
            item {
                OutlinedButton(
                    onClick = {
                        if (Ubicacion.tienePermiso(context)) usarUbicacion(true)
                        else permisoUbicacion.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    },
                    enabled = !obteniendoUbicacion && !estado.cargando,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.LocationOn, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (obteniendoUbicacion) "Obteniendo ubicación..." else "Usar mi ubicación")
                }
            }

            if (estado.cargando || obteniendoUbicacion) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            estado.error?.let { error ->
                item { MensajeError(error) }
            }

            // ---------- Clima actual ----------
            estado.actual?.let { actual ->
                item { TarjetaClimaActual(estado.ubicacion, actual, estado.actualizadoEn) }
            }

            // ---------- Alertas ----------
            if (estado.actual != null) {
                item { Titulo("Alertas (próximos 5 días)") }
                if (estado.alertas.isEmpty()) {
                    item {
                        Text(
                            "Sin alertas de lluvia ni viento fuerte. Las visitas pueden realizarse con normalidad.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    items(estado.alertas) { alerta -> TarjetaAlerta(alerta) }
                }
            }

            // ---------- OT afectadas ----------
            if (ordenesEnRiesgo.isNotEmpty()) {
                item { Titulo("Órdenes programadas en días con alerta") }
                item {
                    Text(
                        "Toca una OT para revisarla y reagendarla con motivo \"Clima\" si es necesario.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                items(ordenesEnRiesgo, key = { it.orden.orden.id }) { riesgo ->
                    TarjetaOrdenEnRiesgo(riesgo, onClick = { onOrdenClick(riesgo.orden.orden.id) })
                }
            }

            // ---------- Pronóstico ----------
            if (estado.dias.isNotEmpty()) {
                item { Titulo("Pronóstico") }
                items(estado.dias) { dia -> FilaPronostico(dia) }
                item {
                    Text(
                        "Umbrales: lluvia con probabilidad ≥ ${(EvaluadorClima.PROBABILIDAD_LLUVIA * 100).roundToInt()} %, " +
                                "viento ≥ ${EvaluadorClima.VIENTO_FUERTE_KMH.roundToInt()} km/h o ráfagas ≥ " +
                                "${EvaluadorClima.RAFAGA_FUERTE_KMH.roundToInt()} km/h, tormentas y nieve. " +
                                "Datos: OpenWeatherMap.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (estado.cargando && estado.actual == null) {
                item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
        }
    }
}

@Composable
private fun Titulo(texto: String) {
    Text(texto, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun MensajeError(mensaje: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            mensaje,
            modifier = Modifier.padding(12.dp),
            color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun TarjetaClimaActual(ubicacion: String?, actual: ClimaActual, actualizadoEn: Long?) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(ubicacion ?: "Ubicación", style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(iconoClima(actual.codigo), style = MaterialTheme.typography.displaySmall)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        "${actual.temperatura.roundToInt()} °C",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(actual.descripcion, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Text(
                "Sensación ${actual.sensacion.roundToInt()} °C · Humedad ${actual.humedad} %",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                "Viento ${actual.vientoKmh.roundToInt()} km/h" +
                        (actual.rafagaKmh?.let { " · Ráfagas ${it.roundToInt()} km/h" } ?: "") +
                        (actual.lluviaUltimaHoraMm?.let { " · Lluvia $it mm/h" } ?: ""),
                style = MaterialTheme.typography.bodySmall
            )
            actualizadoEn?.let {
                Text(
                    "Actualizado ${it.formatearFechaHora()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TarjetaAlerta(alerta: AlertaClima) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    "${alerta.tipo} · ${alerta.fecha.nombreDia()}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Text(
                    "${alerta.desde} a ${alerta.hasta} h · ${alerta.detalle}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }
    }
}

@Composable
private fun TarjetaOrdenEnRiesgo(riesgo: OrdenEnRiesgo, onClick: () -> Unit) {
    val detalle = riesgo.orden
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                "OT #${detalle.orden.id} · ${detalle.orden.fechaVisita.formatearFecha()}",
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                "${detalle.clienteNombre} · ${detalle.localNombre}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                "${detalle.equipoNombre} (${detalle.equipoUbicacion}) · ${detalle.tecnicoNombre}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                riesgo.alertas.joinToString(" · ") { it.tipo } +
                        if (riesgo.esExterior) " — equipo en exterior" else "",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = if (riesgo.esExterior) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FilaPronostico(dia: PronosticoDia) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(iconoClima(dia.codigo), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(dia.fecha.nombreDia(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "${dia.descripcion} · 💧 ${dia.probabilidadLluvia} %" +
                            (if (dia.lluviaMm > 0) " (${"%.1f".format(dia.lluviaMm)} mm)" else "") +
                            " · 💨 ${dia.vientoMaxKmh.roundToInt()} km/h",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Text(
                "${dia.minima.roundToInt()}° / ${dia.maxima.roundToInt()}°",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        HorizontalDivider()
    }
}
