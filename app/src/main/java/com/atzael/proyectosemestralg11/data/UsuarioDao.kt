package com.atzael.proyectosemestralg11.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.atzael.proyectosemestralg11.model.Usuario
import kotlinx.coroutines.flow.Flow

@Dao
interface UsuarioDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUsuario(usuario: Usuario)

    @Query("SELECT * FROM usuarios WHERE rut = :rut")
    suspend fun getUsuarioByRut(rut: String): Usuario?

    @Query("UPDATE usuarios SET avisoDatosAceptado = 1 WHERE rut = :rut")
    suspend fun aceptarAvisoDatos(rut: String)

    @Query("SELECT * FROM usuarios WHERE rol = 'Tecnico' ORDER BY nombre")
    suspend fun getTecnicosList(): List<Usuario>

    @Query("SELECT * FROM usuarios WHERE rol = 'Tecnico' ORDER BY nombre")
    fun getTecnicos(): Flow<List<Usuario>>

    @Query("SELECT * FROM usuarios")
    suspend fun getAllUsuarios(): List<Usuario>

    @Delete
    suspend fun deleteUsuario(usuario: Usuario)
}
