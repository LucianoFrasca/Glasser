package com.glasser.domain.engagement.entity;

/** Qué hizo el alumno. Solo los dos primeros cuentan para la racha: el peso genera evento pero no suma día. */
public enum TipoEvento {
	ENTRENAMIENTO_FINALIZADO(true),
	COMIDA_REGISTRADA(true),
	PESO_REGISTRADO(false);

	private final boolean cuentaParaRacha;

	TipoEvento(boolean cuentaParaRacha) {
		this.cuentaParaRacha = cuentaParaRacha;
	}

	public boolean cuentaParaRacha() {
		return cuentaParaRacha;
	}
}
