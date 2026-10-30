package com.glasser.domain.progreso.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.alumno.entity.Alumno;
import com.glasser.domain.alumno.entity.EstadoAlumno;
import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.auth.entity.Coach;
import com.glasser.domain.auth.entity.Rol;
import com.glasser.domain.auth.entity.Usuario;
import com.glasser.domain.entrenamiento.service.ResultadoDeAlta;
import com.glasser.domain.progreso.dto.FotoProgresoResponse;
import com.glasser.domain.progreso.dto.LimitesProgreso;
import com.glasser.domain.progreso.entity.FotoProgreso;
import com.glasser.domain.progreso.repository.FotoProgresoRepository;
import com.glasser.domain.progreso.storage.AlmacenDeArchivos;
import com.glasser.shared.error.ConsentimientoRequeridoException;
import com.glasser.shared.error.FotoDemasiadoGrandeException;
import com.glasser.shared.error.LimiteDeFotosException;
import com.glasser.shared.error.ProcesamientoSaturadoException;
import com.glasser.shared.error.RecursoNoEncontradoException;
import com.glasser.shared.error.ValidacionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProgresoFotoServiceTests {

	private static final LocalDate HOY = LocalDate.of(2026, 10, 30);
	private static final byte[] ORIGINAL = { 1, 2, 3 };
	private static final byte[] JPEG = { 9, 9, 9, 9 };

	@Mock
	private AlumnoRepository alumnoRepository;
	@Mock
	private FotoProgresoRepository fotoRepository;
	@Mock
	private AlmacenDeArchivos almacen;
	@Mock
	private ProcesadorDeImagen procesador;

	@Mock
	private PlatformTransactionManager transactionManager;

	private final Clock clock = Clock.fixed(Instant.parse("2026-10-30T15:00:00Z"), ZoneOffset.UTC);

	private FotoProgresoService service;
	private Alumno alumno;
	private Alumno otroAlumno;

	@BeforeEach
	void setUp() {
		service = new FotoProgresoService(alumnoRepository, fotoRepository, almacen, procesador, clock,
				transactionManager);
		Usuario usuarioCoach = new Usuario("coach@ejemplo.com", "hash", Rol.COACH, "Lucía", clock.instant());
		ReflectionTestUtils.setField(usuarioCoach, "id", UUID.randomUUID());
		Coach coach = conId(new Coach(usuarioCoach));
		alumno = alumno(coach, true);
		otroAlumno = alumno(coach, true);
		when(alumnoRepository.findById(alumno.getId())).thenReturn(Optional.of(alumno));
		when(alumnoRepository.findById(otroAlumno.getId())).thenReturn(Optional.of(otroAlumno));
		when(procesador.normalizar(ORIGINAL)).thenReturn(JPEG);
		when(fotoRepository.insertarSiNoExiste(any(), any(), any(), any(), anyInt(), any())).thenReturn(1);
	}

	private static <T> T conId(T entidad) {
		ReflectionTestUtils.setField(entidad, "id", UUID.randomUUID());
		return entidad;
	}

	private Alumno alumno(Coach duenio, boolean conConsentimiento) {
		Usuario usuario = new Usuario("juan@ejemplo.com", "hash", Rol.ALUMNO, "Juan", clock.instant());
		ReflectionTestUtils.setField(usuario, "id", UUID.randomUUID());
		Alumno nuevo = conId(new Alumno(usuario, duenio, clock.instant()));
		ReflectionTestUtils.setField(nuevo, "estado", EstadoAlumno.ACTIVO);
		if (conConsentimiento) {
			ReflectionTestUtils.setField(nuevo, "consentimientoEn", clock.instant());
		}
		return nuevo;
	}

	private FotoProgreso foto(UUID id, Alumno duenio, UUID archivo) {
		FotoProgreso f = BeanUtils.instantiateClass(FotoProgreso.class);
		ReflectionTestUtils.setField(f, "id", id);
		ReflectionTestUtils.setField(f, "alumno", duenio);
		ReflectionTestUtils.setField(f, "fecha", HOY);
		ReflectionTestUtils.setField(f, "archivo", archivo);
		ReflectionTestUtils.setField(f, "creadoEn", clock.instant());
		return f;
	}

	// ---- subir ----

	@Test
	void subirUnaFotoNuevaGuardaElJpegReCodificadoConNombreDelServidorYDevuelveCreada() {
		UUID id = UUID.randomUUID();

		ResultadoDeAlta<FotoProgresoResponse> resultado = service.subir(alumno.getId(), id, HOY, ORIGINAL);

		assertThat(resultado.creado()).isTrue();
		assertThat(resultado.recurso()).isEqualTo(new FotoProgresoResponse(id, HOY, clock.instant()));
		ArgumentCaptor<UUID> nombre = ArgumentCaptor.forClass(UUID.class);
		verify(almacen).guardar(nombre.capture(), eq(JPEG));
		assertThat(nombre.getValue()).isNotEqualTo(id);
		verify(fotoRepository).insertarSiNoExiste(eq(id), eq(alumno.getId()), eq(HOY), eq(nombre.getValue()),
				eq(JPEG.length), any(Instant.class));
	}

	@Test
	void reintentarUnaSubidaConElMismoIdEsIdempotenteDa200YNoProcesaNiGuardaElArchivoDeNuevo() {
		UUID id = UUID.randomUUID();
		when(fotoRepository.findById(id)).thenReturn(Optional.of(foto(id, alumno, UUID.randomUUID())));

		ResultadoDeAlta<FotoProgresoResponse> resultado = service.subir(alumno.getId(), id, HOY, ORIGINAL);

		assertThat(resultado.creado()).isFalse();
		assertThat(resultado.recurso().id()).isEqualTo(id);
		verify(procesador, never()).normalizar(any());
		verify(almacen, never()).guardar(any(), any());
		verify(fotoRepository, never()).insertarSiNoExiste(any(), any(), any(), any(), anyInt(), any());
	}

	@Test
	void unIdDeFotoDeOtroAlumnoResponde404YNoGuardaNada() {
		UUID id = UUID.randomUUID();
		when(fotoRepository.findById(id)).thenReturn(Optional.of(foto(id, otroAlumno, UUID.randomUUID())));

		assertThatThrownBy(() -> service.subir(alumno.getId(), id, HOY, ORIGINAL))
				.isInstanceOf(RecursoNoEncontradoException.class);
		verify(almacen, never()).guardar(any(), any());
	}

	@Test
	void dosPedidosSimultaneosConElMismoIdDejanUnaSolaFotoYElPerdedorBorraSuArchivoYDevuelveLaGanadora() {
		UUID id = UUID.randomUUID();
		when(fotoRepository.insertarSiNoExiste(any(), any(), any(), any(), anyInt(), any())).thenReturn(0);
		when(fotoRepository.findByIdAndAlumnoId(id, alumno.getId()))
				.thenReturn(Optional.of(foto(id, alumno, UUID.randomUUID())));

		ResultadoDeAlta<FotoProgresoResponse> resultado = service.subir(alumno.getId(), id, HOY, ORIGINAL);

		assertThat(resultado.creado()).isFalse();
		ArgumentCaptor<UUID> guardado = ArgumentCaptor.forClass(UUID.class);
		verify(almacen).guardar(guardado.capture(), any());
		verify(almacen).borrar(guardado.getValue());
	}

	@Test
	void siElIdSeLlevoOtroAlumnoEnLaCarreraResponde404YBorraElArchivo() {
		UUID id = UUID.randomUUID();
		when(fotoRepository.insertarSiNoExiste(any(), any(), any(), any(), anyInt(), any())).thenReturn(0);
		when(fotoRepository.findByIdAndAlumnoId(id, alumno.getId())).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.subir(alumno.getId(), id, HOY, ORIGINAL))
				.isInstanceOf(RecursoNoEncontradoException.class);
		verify(almacen).borrar(any());
	}

	@Test
	void siFallaLaBaseSeBorraElArchivoYSePropagaElError() {
		when(fotoRepository.insertarSiNoExiste(any(), any(), any(), any(), anyInt(), any()))
				.thenThrow(new DataIntegrityViolationException("falla"));

		assertThatThrownBy(() -> service.subir(alumno.getId(), UUID.randomUUID(), HOY, ORIGINAL))
				.isInstanceOf(DataIntegrityViolationException.class);
		ArgumentCaptor<UUID> guardado = ArgumentCaptor.forClass(UUID.class);
		verify(almacen).guardar(guardado.capture(), any());
		verify(almacen).borrar(guardado.getValue());
	}

	@Test
	void siLaTransaccionDelInsertTerminaEnRollbackSeBorraElArchivoYSiSeConfirmaNo() {
		TransactionSynchronizationManager.initSynchronization();
		try {
			service.subir(alumno.getId(), UUID.randomUUID(), HOY, ORIGINAL);
			ArgumentCaptor<UUID> guardado = ArgumentCaptor.forClass(UUID.class);
			verify(almacen).guardar(guardado.capture(), any());
			List<TransactionSynchronization> sincronizaciones = TransactionSynchronizationManager.getSynchronizations();
			assertThat(sincronizaciones).hasSize(1);

			sincronizaciones.get(0).afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
			verify(almacen, never()).borrar(any());

			sincronizaciones.get(0).afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
			verify(almacen).borrar(guardado.getValue());
		}
		finally {
			TransactionSynchronizationManager.clearSynchronization();
		}
	}

	@Test
	void sinCupoParaProcesarNoSeGuardaArchivoNiFila() {
		when(procesador.normalizar(ORIGINAL)).thenThrow(new ProcesamientoSaturadoException());

		assertThatThrownBy(() -> service.subir(alumno.getId(), UUID.randomUUID(), HOY, ORIGINAL))
				.isInstanceOf(ProcesamientoSaturadoException.class);
		verify(almacen, never()).guardar(any(), any());
		verify(fotoRepository, never()).insertarSiNoExiste(any(), any(), any(), any(), anyInt(), any());
	}

	@Test
	void siFallaElArchivoNoSeInsertaNingunaFila() {
		org.mockito.Mockito.doThrow(new java.io.UncheckedIOException(new java.io.IOException("disco lleno")))
				.when(almacen).guardar(any(), any());

		assertThatThrownBy(() -> service.subir(alumno.getId(), UUID.randomUUID(), HOY, ORIGINAL))
				.isInstanceOf(java.io.UncheckedIOException.class);
		verify(fotoRepository, never()).insertarSiNoExiste(any(), any(), any(), any(), anyInt(), any());
	}

	@Test
	void conCienFotosYaSubidasLaSiguienteSeRechazaConElLimite() {
		when(fotoRepository.countByAlumnoId(alumno.getId())).thenReturn((long) LimitesProgreso.FOTOS_POR_ALUMNO_MAX);

		assertThatThrownBy(() -> service.subir(alumno.getId(), UUID.randomUUID(), HOY, ORIGINAL))
				.isInstanceOf(LimiteDeFotosException.class);
		verify(almacen, never()).guardar(any(), any());
	}

	@Test
	void conNoventaYNueveFotosLaCentesimaSeAcepta() {
		when(fotoRepository.countByAlumnoId(alumno.getId())).thenReturn(99L);

		assertThat(service.subir(alumno.getId(), UUID.randomUUID(), HOY, ORIGINAL).creado()).isTrue();
	}

	@Test
	void unaFotoDeMasDe5MbSeRechazaSinProcesarla() {
		byte[] grande = new byte[LimitesProgreso.FOTO_BYTES_MAX + 1];

		assertThatThrownBy(() -> service.subir(alumno.getId(), UUID.randomUUID(), HOY, grande))
				.isInstanceOf(FotoDemasiadoGrandeException.class);
		verify(procesador, never()).normalizar(any());
	}

	@Test
	void unaFotoInvalidaQueRechazaElProcesadorNoGuardaArchivoNiFila() {
		when(procesador.normalizar(ORIGINAL)).thenThrow(new ValidacionException("no es una foto"));

		assertThatThrownBy(() -> service.subir(alumno.getId(), UUID.randomUUID(), HOY, ORIGINAL))
				.isInstanceOf(ValidacionException.class);
		verify(almacen, never()).guardar(any(), any());
		verify(fotoRepository, never()).insertarSiNoExiste(any(), any(), any(), any(), anyInt(), any());
	}

	@Test
	void sinArchivoOSinFechaOConFechaFuturaOAnteriorA2020SeRechaza() {
		UUID id = UUID.randomUUID();
		assertThatThrownBy(() -> service.subir(alumno.getId(), id, HOY, new byte[0]))
				.isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> service.subir(alumno.getId(), id, null, ORIGINAL))
				.isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> service.subir(alumno.getId(), id, HOY.plusDays(1), ORIGINAL))
				.isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> service.subir(alumno.getId(), id, LocalDate.of(2019, 12, 31), ORIGINAL))
				.isInstanceOf(ValidacionException.class);
	}

	@Test
	void sinConsentimientoNoSeSubeLaFoto() {
		Alumno sinConsentimiento = alumno(alumno.getCoach(), false);
		when(alumnoRepository.findById(sinConsentimiento.getId())).thenReturn(Optional.of(sinConsentimiento));

		assertThatThrownBy(() -> service.subir(sinConsentimiento.getId(), UUID.randomUUID(), HOY, ORIGINAL))
				.isInstanceOf(ConsentimientoRequeridoException.class);
		verify(almacen, never()).guardar(any(), any());
	}

	// ---- listar, archivo y borrar ----

	@Test
	void listarDevuelveSoloMetadatosDeLasFotosDelAlumno() {
		UUID id = UUID.randomUUID();
		when(fotoRepository.findByAlumnoIdOrderByFechaDescCreadoEnDesc(alumno.getId()))
				.thenReturn(List.of(foto(id, alumno, UUID.randomUUID())));

		assertThat(service.listar(alumno.getId())).containsExactly(new FotoProgresoResponse(id, HOY, clock.instant()));
	}

	@Test
	void descargarUnaFotoPropiaDevuelveElContenidoDelAlmacen() {
		UUID id = UUID.randomUUID();
		UUID archivo = UUID.randomUUID();
		when(fotoRepository.findByIdAndAlumnoId(id, alumno.getId())).thenReturn(Optional.of(foto(id, alumno, archivo)));
		when(almacen.leer(archivo)).thenReturn(Optional.of(JPEG));

		assertThat(service.archivo(alumno.getId(), id)).isEqualTo(JPEG);
	}

	@Test
	void descargarUnaFotoAjenaOSinArchivoResponde404() {
		UUID id = UUID.randomUUID();
		UUID archivo = UUID.randomUUID();
		when(fotoRepository.findByIdAndAlumnoId(id, otroAlumno.getId()))
				.thenReturn(Optional.of(foto(id, otroAlumno, archivo)));

		assertThatThrownBy(() -> service.archivo(alumno.getId(), id)).isInstanceOf(RecursoNoEncontradoException.class);

		when(fotoRepository.findByIdAndAlumnoId(id, alumno.getId())).thenReturn(Optional.of(foto(id, alumno, archivo)));
		when(almacen.leer(archivo)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> service.archivo(alumno.getId(), id)).isInstanceOf(RecursoNoEncontradoException.class);
	}

	@Test
	void borrarUnaFotoPropiaBorraLaFilaYElArchivo() {
		UUID id = UUID.randomUUID();
		UUID archivo = UUID.randomUUID();
		FotoProgreso propia = foto(id, alumno, archivo);
		when(fotoRepository.findByIdAndAlumnoId(id, alumno.getId())).thenReturn(Optional.of(propia));

		service.borrar(alumno.getId(), id);

		verify(fotoRepository).delete(propia);
		verify(almacen).borrar(archivo);
	}

	@Test
	void borrarUnaFotoAjenaResponde404YNoToca() {
		UUID id = UUID.randomUUID();

		assertThatThrownBy(() -> service.borrar(alumno.getId(), id)).isInstanceOf(RecursoNoEncontradoException.class);
		verify(fotoRepository, never()).delete(any());
		verify(almacen, never()).borrar(any());
	}
}
