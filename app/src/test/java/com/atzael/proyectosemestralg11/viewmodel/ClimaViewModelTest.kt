package com.atzael.proyectosemestralg11.viewmodel

import com.atzael.proyectosemestralg11.data.OrdenTrabajoDao
import com.atzael.proyectosemestralg11.data.remote.CiudadDto
import com.atzael.proyectosemestralg11.data.remote.ClimaActualDto
import com.atzael.proyectosemestralg11.data.remote.CondicionDto
import com.atzael.proyectosemestralg11.data.remote.MedicionesDto
import com.atzael.proyectosemestralg11.data.remote.OpenWeatherApi
import com.atzael.proyectosemestralg11.data.remote.PronosticoDto
import com.atzael.proyectosemestralg11.data.remote.VientoDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import okhttp3.ResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ClimaViewModelTest {

    private val api = mockk<OpenWeatherApi>()
    private val ordenDao = mockk<OrdenTrabajoDao>(relaxed = true)

    private val actual = ClimaActualDto(
        nombre = "Santiago",
        fecha = 1_765_810_800,
        zonaHoraria = -10800,
        condiciones = listOf(CondicionDto(800, "Clear", "cielo claro", "01d")),
        mediciones = MedicionesDto(22.4, 21.9, 20.0, 25.0, 40),
        viento = VientoDto(3.0)
    )

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        every { ordenDao.getAllConDetalle() } returns flowOf(emptyList())
        coEvery { api.buscarCiudad(any(), any()) } returns
                listOf(CiudadDto("Santiago", mapOf("es" to "Santiago"), -33.45, -70.66, "CL", "Santiago Metropolitan Region"))
        coEvery { api.climaActual(any(), any()) } returns actual
        coEvery { api.pronostico(any(), any()) } returns PronosticoDto(items = emptyList())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `al abrir consulta la ciudad por defecto y muestra el clima actual`() {
        val viewModel = ClimaViewModel(api, ordenDao, apiKeyConfigurada = true, reloj = { 42L })

        val estado = viewModel.uiState.value
        assertFalse(estado.cargando)
        assertNull(estado.error)
        assertEquals("Santiago, Santiago Metropolitan Region, CL", estado.ubicacion)
        assertEquals(22.4, estado.actual!!.temperatura, 0.001)
        assertEquals("Cielo claro", estado.actual!!.descripcion)
        assertEquals(42L, estado.actualizadoEn)
        coVerify { api.climaActual(-33.45, -70.66) }
    }

    @Test
    fun `sin API key no llama al servicio y explica como configurarla`() {
        val viewModel = ClimaViewModel(api, ordenDao, apiKeyConfigurada = false)

        assertTrue(viewModel.uiState.value.error!!.contains("OPENWEATHER_API_KEY"))
        coVerify(exactly = 0) { api.buscarCiudad(any(), any()) }
    }

    @Test
    fun `ciudad inexistente muestra error`() {
        coEvery { api.buscarCiudad("Ciudad Falsa", any()) } returns emptyList()
        val viewModel = ClimaViewModel(api, ordenDao, apiKeyConfigurada = true)

        viewModel.buscarCiudad("Ciudad Falsa")

        assertTrue(viewModel.uiState.value.error!!.contains("No se encontró la ciudad"))
    }

    @Test
    fun `por coordenadas usa la geocodificacion inversa para el nombre`() {
        coEvery { api.ciudadPorCoordenadas(-36.82, -73.05, any()) } returns
                listOf(CiudadDto("Concepción", null, -36.82, -73.05, "CL", null))
        val viewModel = ClimaViewModel(api, ordenDao, apiKeyConfigurada = true)

        viewModel.buscarPorCoordenadas(-36.82, -73.05)

        assertEquals("Concepción, CL", viewModel.uiState.value.ubicacion)
    }

    @Test
    fun `traduce los errores de red y de la API`() {
        val http401 = HttpException(Response.error<Any>(401, ResponseBody.create(null, "")))
        assertTrue(ClimaViewModel.mensajeDeError(http401).contains("API key"))
        assertTrue(ClimaViewModel.mensajeDeError(IOException()).contains("Sin conexión"))
    }
}
