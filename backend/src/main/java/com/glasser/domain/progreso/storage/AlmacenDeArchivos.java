package com.glasser.domain.progreso.storage;

import java.util.Optional;
import java.util.UUID;

/**
 * Dónde viven los archivos de las fotos. El nombre lo genera siempre el servidor (un UUID): ningún dato del
 * cliente forma parte de la ubicación. Un fallo de entrada o salida se informa con
 * {@link java.io.UncheckedIOException}.
 */
public interface AlmacenDeArchivos {

	/** Guarda el contenido de forma atómica: o queda el archivo completo o no queda nada. */
	void guardar(UUID nombre, byte[] contenido);

	/** El contenido del archivo, o vacío si no existe. */
	Optional<byte[]> leer(UUID nombre);

	/** Borra el archivo; que no exista no es un error. */
	void borrar(UUID nombre);
}
