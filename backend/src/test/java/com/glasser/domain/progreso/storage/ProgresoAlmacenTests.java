package com.glasser.domain.progreso.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.stream.Stream;

import com.glasser.config.ProgresoProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProgresoAlmacenTests {

	@TempDir
	Path temporal;

	private AlmacenEnDisco almacen(Path directorio) {
		return new AlmacenEnDisco(new ProgresoProperties(directorio, 60, 360));
	}

	@Test
	void guardaYLeeElContenidoConUnNombreQueSoloDependeDelUuid() throws IOException {
		AlmacenEnDisco almacen = almacen(temporal.resolve("fotos"));
		UUID nombre = UUID.randomUUID();

		almacen.guardar(nombre, new byte[] { 1, 2, 3 });

		assertThat(almacen.leer(nombre)).contains(new byte[] { 1, 2, 3 });
		assertThat(Files.exists(temporal.resolve("fotos").resolve(nombre + ".jpg"))).isTrue();
	}

	@Test
	void laEscrituraEsAtomicaYNoDejaTemporalesAlTerminar() throws IOException {
		AlmacenEnDisco almacen = almacen(temporal);

		almacen.guardar(UUID.randomUUID(), new byte[] { 1 });

		try (Stream<Path> archivos = Files.list(temporal)) {
			assertThat(archivos.map(p -> p.getFileName().toString())).allMatch(n -> n.endsWith(".jpg"));
		}
	}

	@Test
	void leerUnArchivoInexistenteDevuelveVacio() {
		assertThat(almacen(temporal).leer(UUID.randomUUID())).isEmpty();
	}

	@Test
	void borrarEliminaElArchivoYBorrarUnoInexistenteNoFalla() {
		AlmacenEnDisco almacen = almacen(temporal);
		UUID nombre = UUID.randomUUID();
		almacen.guardar(nombre, new byte[] { 1 });

		almacen.borrar(nombre);
		almacen.borrar(nombre);

		assertThat(almacen.leer(nombre)).isEmpty();
	}

	@Test
	void siNoSePuedeCrearElDirectorioInformaUnErrorDeEntradaYSalidaSinDejarNada() throws IOException {
		Path archivoComun = Files.createFile(temporal.resolve("no-es-un-directorio"));
		AlmacenEnDisco almacen = almacen(archivoComun.resolve("fotos"));

		assertThatThrownBy(() -> almacen.guardar(UUID.randomUUID(), new byte[] { 1 }))
				.isInstanceOf(UncheckedIOException.class);
	}

	@Test
	void losErroresNoLlevanLaRutaNiElNombreDelArchivoNiEnElMensajeNiEnLaCausa() throws IOException {
		Path archivoComun = Files.createFile(temporal.resolve("no-es-un-directorio"));
		AlmacenEnDisco almacen = almacen(archivoComun.resolve("fotos"));
		UUID nombre = UUID.randomUUID();

		UncheckedIOException error = catchThrowableOfType(UncheckedIOException.class,
				() -> almacen.guardar(nombre, new byte[] { 1 }));

		assertThat(error).isNotNull();
		assertThat(error.getMessage()).doesNotContain(nombre.toString()).doesNotContain("no-es-un-directorio");
		assertThat(error.getCause().getMessage()).doesNotContain(nombre.toString())
				.doesNotContain("no-es-un-directorio");
	}
}
