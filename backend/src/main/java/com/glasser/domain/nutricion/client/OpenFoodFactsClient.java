package com.glasser.domain.nutricion.client;

import java.util.Optional;

/** Consulta de productos por código de barras en Open Food Facts. */
public interface OpenFoodFactsClient {

	/**
	 * @param codigoBarras solo dígitos, de 8 a 14 (el service ya lo validó)
	 * @return el producto, o vacío si Open Food Facts no lo conoce, no tiene datos nutricionales completos
	 *         o no responde a tiempo. Nunca lanza por fallas de red.
	 */
	Optional<ProductoExterno> buscarPorCodigoBarras(String codigoBarras);
}
