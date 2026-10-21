package com.glasser.android.testutil

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.glasser.android.core.datastore.CifradorAesGcm
import com.glasser.android.core.datastore.SesionGuardada
import com.glasser.android.core.datastore.SessionDataStore
import com.glasser.android.core.datastore.UsuarioGuardado
import com.glasser.android.core.network.auth.dto.AuthResponseDto
import com.glasser.android.core.network.auth.dto.UsuarioDto
import java.io.File
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response

/** Clave AES-256 de la JVM: reemplaza a la del Android Keystore, que no existe en los tests locales. */
fun claveDePrueba(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

fun crearSessionDataStore(
    archivo: File,
    scope: CoroutineScope,
    io: CoroutineDispatcher,
    clave: SecretKey = claveDePrueba(),
): SessionDataStore = SessionDataStore(
    dataStore = PreferenceDataStoreFactory.create(scope = scope, produceFile = { archivo }),
    cifrador = CifradorAesGcm { clave },
    io = io,
)

const val ID_USUARIO = "6f1c2a9e-0d4b-4e7a-9c1f-2b3d4e5f6a7b"
const val ID_COACH = "0a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d"

const val ID_OTRO_USUARIO = "9e8d7c6b-5a4f-4e3d-8c2b-1a0f9e8d7c6b"

fun usuarioGuardado(nombre: String = "Lucía Pérez", rol: String = "COACH", id: String = ID_USUARIO) = UsuarioGuardado(
    id = id,
    nombre = nombre,
    email = "lucia@ejemplo.com",
    rol = rol,
    coachId = ID_COACH,
)

fun sesionGuardada(
    access: String = "access-1",
    refresh: String = "refresh-1",
    usuario: UsuarioGuardado = usuarioGuardado(),
) = SesionGuardada(
    accessToken = access,
    refreshToken = refresh,
    usuario = usuario,
)

fun usuarioDto(nombre: String = "Lucía Pérez", rol: String = "COACH", id: String = ID_USUARIO) = UsuarioDto(
    id = id,
    nombre = nombre,
    email = "lucia@ejemplo.com",
    rol = rol,
    coachId = ID_COACH,
)

fun authResponse(access: String, refresh: String, usuario: UsuarioDto = usuarioDto()) = AuthResponseDto(
    accessToken = access,
    refreshToken = refresh,
    tipo = "Bearer",
    expiraEnSegundos = 900,
    usuario = usuario,
)

/** Lo que tira Retrofit ante una respuesta no exitosa, con un cuerpo `ApiError`. */
fun errorHttp(codigo: Int, codigoApi: String = "ERROR"): HttpException = HttpException(
    Response.error<Any>(
        codigo,
        """{"codigo":"$codigoApi","mensaje":"Mensaje del backend","detalles":[]}"""
            .toResponseBody("application/json".toMediaType()),
    ),
)
