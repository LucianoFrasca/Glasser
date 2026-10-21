package com.glasser.android.testutil

import com.glasser.android.feature.alumnos.data.AltaAlumnoRequestDto
import com.glasser.android.feature.alumnos.data.AltaAlumnoResponseDto
import com.glasser.android.feature.alumnos.data.AlumnoApi
import com.glasser.android.feature.alumnos.data.AlumnoDto
import com.glasser.android.feature.alumnos.data.ConsentimientoRequestDto
import com.glasser.android.feature.alumnos.data.EditarAlumnoRequestDto
import java.util.concurrent.CopyOnWriteArrayList

/** [AlumnoApi] en memoria. Cada test define qué responde; si no lo define, falla. */
class FakeAlumnoApi : AlumnoApi {

    var alListar: suspend () -> List<AlumnoDto> = { error("listar no configurado") }
    var alAlta: suspend (AltaAlumnoRequestDto) -> AltaAlumnoResponseDto = { error("alta no configurada") }
    var alDetalle: suspend (String) -> AlumnoDto = { error("detalle no configurado") }
    var alEditar: suspend (String, EditarAlumnoRequestDto) -> AlumnoDto = { _, _ -> error("editar no configurado") }
    var alPausar: suspend (String) -> AlumnoDto = { error("pausar no configurado") }
    var alReactivar: suspend (String) -> AlumnoDto = { error("reactivar no configurado") }
    var alBaja: suspend (String) -> Unit = { error("baja no configurada") }
    var alConsentimiento: suspend (ConsentimientoRequestDto) -> AlumnoDto = { error("consentimiento no configurado") }

    val altasRecibidas = CopyOnWriteArrayList<AltaAlumnoRequestDto>()
    val consentimientosRecibidos = CopyOnWriteArrayList<ConsentimientoRequestDto>()

    override suspend fun listar(): List<AlumnoDto> = alListar()

    override suspend fun alta(request: AltaAlumnoRequestDto): AltaAlumnoResponseDto {
        altasRecibidas += request
        return alAlta(request)
    }

    override suspend fun detalle(id: String): AlumnoDto = alDetalle(id)

    override suspend fun editar(id: String, request: EditarAlumnoRequestDto): AlumnoDto = alEditar(id, request)

    override suspend fun pausar(id: String): AlumnoDto = alPausar(id)

    override suspend fun reactivar(id: String): AlumnoDto = alReactivar(id)

    override suspend fun baja(id: String): Unit = alBaja(id)

    override suspend fun aceptarConsentimiento(request: ConsentimientoRequestDto): AlumnoDto {
        consentimientosRecibidos += request
        return alConsentimiento(request)
    }
}
