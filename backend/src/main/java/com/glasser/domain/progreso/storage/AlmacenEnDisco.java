package com.glasser.domain.progreso.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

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
	private static final String PREFIJO_TEMPORAL = "subida-";
	private static final String SUFIJO_TEMPORAL = ".tmp";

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
			temporal = Files.createTempFile(base, PREFIJO_TEMPORAL, SUFIJO_TEMPORAL);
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

	@Override
	public List<UUID> listarAnterioresA(Instant limite) {
		List<UUID> nombres = new ArrayList<>();
		for (Path archivo : archivosAnterioresA(limite)) {
			String nombre = archivo.getFileName().toString();
			if (nombre.endsWith(EXTENSION)) {
				try {
					nombres.add(UUID.fromString(nombre.substring(0, nombre.length() - EXTENSION.length())));
				}
				catch (IllegalArgumentException ajeno) {
					// No es una foto nuestra (el nombre no es un UUID): nunca se toca.
				}
			}
		}
		return nombres;
	}

	@Override
	public int borrarTemporalesAnterioresA(Instant limite) {
		int borrados = 0;
		for (Path archivo : archivosAnterioresA(limite)) {
			String nombre = archivo.getFileName().toString();
			if (nombre.startsWith(PREFIJO_TEMPORAL) && nombre.endsWith(SUFIJO_TEMPORAL)) {
				try {
					if (Files.deleteIfExists(archivo)) {
						borrados++;
					}
				}
				catch (IOException e) {
					throw falla("No se pudo borrar un temporal de subida.", e);
				}
			}
		}
		return borrados;
	}

	/** Archivos regulares del directorio base, sin recorrer subcarpetas, anteriores al límite; sin directorio, ninguno. */
	private List<Path> archivosAnterioresA(Instant limite) {
		if (!Files.isDirectory(base)) {
			return List.of();
		}
		try (Stream<Path> archivos = Files.list(base)) {
			return archivos.filter(Files::isRegularFile).filter(a -> modificadoAntesDe(a, limite)).toList();
		}
		catch (IOException e) {
			throw falla("No se pudo listar el directorio de fotos.", e);
		}
	}

	private static boolean modificadoAntesDe(Path archivo, Instant limite) {
		try {
			return Files.getLastModifiedTime(archivo).toInstant().isBefore(limite);
		}
		catch (IOException e) {
			return false; // desapareció mientras se listaba: no hay nada que barrer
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
