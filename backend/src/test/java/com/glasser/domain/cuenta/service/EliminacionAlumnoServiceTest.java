package com.glasser.domain.cuenta.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.cuenta.repository.DatosDelAlumnoRepository;
import com.glasser.domain.progreso.storage.AlmacenDeArchivos;
import com.glasser.shared.error.RecursoNoEncontradoException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EliminacionAlumnoServiceTest {

	@Mock
	private AlumnoRepository alumnoRepository;
	@Mock
	private DatosDelAlumnoRepository datosRepository;
	@Mock
	private AlmacenDeArchivos almacen;

	private EliminacionAlumnoService service;
	private final UUID alumnoId = UUID.randomUUID();
	private final UUID archivo1 = UUID.randomUUID();
	private final UUID archivo2 = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		service = new EliminacionAlumnoService(alumnoRepository, datosRepository, almacen);
		when(alumnoRepository.existsById(alumnoId)).thenReturn(true);
		when(datosRepository.archivosDeFotos(alumnoId)).thenReturn(List.of(archivo1, archivo2));
		TransactionSynchronizationManager.initSynchronization();
	}

	@AfterEach
	void limpiarSincronizacion() {
		TransactionSynchronizationManager.clearSynchronization();
	}

	private void commit() {
		TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
	}

	@Test
	void eliminaConLaFuncionSqlDelAlumnoDelParametro() {
		service.eliminar(alumnoId);

		verify(datosRepository).eliminarDatos(alumnoId);
	}

	@Test
	void losArchivosSeBorranSoloEnAfterCommitYNoAntes() {
		service.eliminar(alumnoId);

		verify(almacen, never()).borrar(any());
		commit();

		InOrder orden = inOrder(almacen);
		orden.verify(almacen).borrar(archivo1);
		orden.verify(almacen).borrar(archivo2);
	}

	@Test
	void siLaTransaccionHaceRollbackNoSeBorraNingunArchivo() {
		service.eliminar(alumnoId);

		TransactionSynchronizationManager.getSynchronizations()
				.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

		verifyNoInteractions(almacen);
	}

	@Test
	void siLaFuncionSqlFallaNoSeRegistraElBorradoDeArchivos() {
		doThrow(new IllegalStateException("falla")).when(datosRepository).eliminarDatos(alumnoId);

		assertThatThrownBy(() -> service.eliminar(alumnoId)).isInstanceOf(IllegalStateException.class);

		assertThat(TransactionSynchronizationManager.getSynchronizations()).isEmpty();
		verifyNoInteractions(almacen);
	}

	@Test
	void unFalloAlBorrarUnArchivoNoPropagaYSeSigueConLosDemas() {
		doThrow(new java.io.UncheckedIOException(new java.io.IOException("disco"))).when(almacen).borrar(archivo1);
		service.eliminar(alumnoId);

		commit();

		verify(almacen).borrar(archivo2);
	}

	@Test
	void alumnoInexistenteResponde404YNoTocaNada() {
		UUID otroId = UUID.randomUUID();
		when(alumnoRepository.existsById(otroId)).thenReturn(false);

		assertThatThrownBy(() -> service.eliminar(otroId)).isInstanceOf(RecursoNoEncontradoException.class);

		verify(datosRepository, never()).eliminarDatos(otroId);
		verifyNoInteractions(almacen);
	}
}
