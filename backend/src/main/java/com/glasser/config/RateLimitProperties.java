package com.glasser.config;

import java.util.Set;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Límites de pedidos (D-182). Todos son por minuto y por instancia del backend. Las rutas públicas se
 * cuentan por IP; las escrituras autenticadas y la consulta por código de barras, por usuario.
 *
 * @param loginPorMinuto          {@code POST /api/auth/login}, por IP (las IPv6 se agrupan por /64)
 * @param loginPorCuentaPorMinuto {@code POST /api/auth/login}, por cuenta (email normalizado): frena el ataque a una
 *                                cuenta repartido entre muchas IP; más alto que el de IP para que no sirva para bloquear a alguien
 * @param registroCoachPorMinuto  {@code POST /api/auth/registro-coach}, por IP
 * @param refreshPorMinuto        {@code POST /api/auth/refresh}, por IP
 * @param logoutPorMinuto         {@code POST /api/auth/logout}, por IP
 * @param escriturasPorMinuto     ritmo sostenido de {@code POST}, {@code PUT} y {@code DELETE} autenticados, por usuario
 * @param escriturasRafaga        tope acumulable de escrituras: absorbe la ráfaga de una sincronización de la cola offline
 * @param codigoBarrasPorMinuto   {@code GET /api/alimentos/codigo-barras/{codigo}}, por usuario
 * @param expiracionMinutos       minutos sin pedidos tras los que se descarta el contador de una clave
 * @param maxContadores           tope de claves en memoria; al pasarlo se descartan las menos usadas
 * @param proxiesDeConfianza      IPs o rangos CIDR (por ejemplo {@code 10.0.0.0/8}) de los proxies que pueden mandar {@code X-Forwarded-For}; vacío: se ignora ese header.
 *                           Detrás de un proxy es obligatorio: sin esto todos los clientes comparten la IP del proxy. Se valida al arrancar
 */
@Validated
@ConfigurationProperties(prefix = "glasser.rate-limit")
public record RateLimitProperties(
		@DefaultValue("10") @Min(1) int loginPorMinuto,
		@DefaultValue("30") @Min(1) int loginPorCuentaPorMinuto,
		@DefaultValue("5") @Min(1) int registroCoachPorMinuto,
		@DefaultValue("20") @Min(1) int refreshPorMinuto,
		@DefaultValue("20") @Min(1) int logoutPorMinuto,
		@DefaultValue("120") @Min(1) int escriturasPorMinuto,
		@DefaultValue("300") @Min(1) int escriturasRafaga,
		@DefaultValue("30") @Min(1) int codigoBarrasPorMinuto,
		@DefaultValue("10") @Min(1) int expiracionMinutos,
		@DefaultValue("100000") @Min(1) int maxContadores,
		@DefaultValue Set<String> proxiesDeConfianza) {
}
