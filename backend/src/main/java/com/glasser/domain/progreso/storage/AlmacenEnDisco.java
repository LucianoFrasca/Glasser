package com.glasser.domain.progreso.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;
import java.util.UUID;

import com.glasser.config.ProgresoProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Guarda las fotos como {@code <uuid>.jpg} en un único directorio local. La ruta final se verifica contra el
 * directorio base y la escritura es atómica (archivo temporal en el mismo directorio y movimiento).
 */
@Component
@EnableConfigurationProperties(ProgresoProperties.class)
public class AlmacenEnDisco implements AlmacenDeArchivos {

	private static final String EXTENSION = ".jpg";

	private final Path base;

	public AlmacenEnDisco(ProgresoProperties properties) {
		this.base = properties.directorio().toAbsolutePath().normalize();
	}

	@Override
	public void guardar(UUID nombre, byte[] contenido) {
		Path destino = ruta(nombre);
		Path temporal = null;
		try {
			Files.createDirectories(base);
			temporal = Files.createTempFile(base, "subida-", ".tmp");
			Files.write(temporal, contenido);
			Files.move(temporal, destino, StandardCopyOption.ATOMIC_MOVE);
		}
		catch (IOException e) {
			borrarTemporal(temporal);
			throw falla("No se pudo guardar la foto.", e);
		}
	}

	@Override
	public Optional<byte[]> leer(UUID nombre) {
		try {
			return Optional.of(Files.readAllBytes(ruta(nombre)));
		}
		catch (NoSuchFileException e) {
			return Optional.empty();
		}
		catch (IOException e) {
			throw falla("No se pudo leer la foto.", e);
		}
	}

	@Override
	public void borrar(UUID nombre) {
		try {
			Files.deleteIfExists(ruta(nombre));
		}
		catch (IOException e) {
			throw falla("No se pudo borrar la foto.", e);
		}
	}

	/** La ruta sale solo del UUID; igual se comprueba que no se salga del directorio base. */
	private Path ruta(UUID nombre) {
		Path ruta = base.resolve(nombre + EXTENSION).normalize();
		if (!ruta.startsWith(base) || !base.equals(ruta.getParent())) {
			throw new IllegalStateException("La ruta del archivo queda fuera del directorio de fotos.");
		}
		return ruta;
	}

	/**
	 * Las excepciones de E/S del JDK llevan la ruta absoluta en su mensaje: la causa se reemplaza por una que solo
	 * dice la clase del fallo, para que ni el mensaje ni la causa lleguen al log con el nombre del archivo.
	 */
	private static UncheckedIOException falla(String mensaje, IOException original) {
		return new UncheckedIOException(mensaje, new IOException(original.getClass().getSimpleName()));
	}

	private static void borrarTemporal(Path temporal) {
		if (temporal == null) {
			return;
		}
		try {
			Files.deleteIfExists(temporal);
		}
		catch (IOException ignorada) {
			// Ya se está informando el error original; un temporal huérfano no cambia el resultado.
		}
	}
}
