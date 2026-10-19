package com.glasser.domain.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

import com.glasser.config.JwtProperties;
import com.glasser.domain.auth.entity.RefreshToken;
import com.glasser.domain.auth.entity.Rol;
import com.glasser.domain.auth.entity.Usuario;
import com.glasser.domain.auth.repository.RefreshTokenRepository;
import com.glasser.shared.error.SesionInvalidaException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTests {

	private static final Instant AHORA = Instant.parse("2026-10-19T12:00:00Z");

	@Mock
	private RefreshTokenRepository repository;

	private RefreshTokenService service;
	private Usuario usuario;

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(AHORA, ZoneOffset.UTC);
		service = new RefreshTokenService(repository,
				new JwtProperties("x".repeat(32), 15, 30), clock);
		usuario = new Usuario("ana@ejemplo.com", "hash", Rol.COACH, "Ana", AHORA);
		ReflectionTestUtils.setField(usuario, "id", UUID.randomUUID());
	}

	@Test
	void emitirGuardaSoloElHashSha256YVenceALos30Dias() {
		String valor = service.emitir(usuario);

		ArgumentCaptor<RefreshToken> guardado = ArgumentCaptor.forClass(RefreshToken.class);
		verify(repository).save(guardado.capture());
		assertThat(guardado.getValue().getHash())
				.isNotEqualTo(valor)
				.isEqualTo(RefreshTokenService.hash(valor))
				.hasSize(64);
		assertThat(guardado.getValue().getExpiraEn()).isEqualTo(AHORA.plusSeconds(30L * 24 * 3600));
		assertThat(Base64.getUrlDecoder().decode(valor)).hasSizeGreaterThanOrEqualTo(32);
	}

	@Test
	void emitirGeneraUnValorDistintoCadaVez() {
		assertThat(service.emitir(usuario)).isNotEqualTo(service.emitir(usuario));
	}

	@Test
	void rotarRevocaElTokenVigenteYDevuelveSuDueño() {
		RefreshToken token = new RefreshToken(usuario, RefreshTokenService.hash("vigente"),
				AHORA.plusSeconds(60), AHORA.minusSeconds(60));
		when(repository.findByHash(RefreshTokenService.hash("vigente"))).thenReturn(Optional.of(token));

		Usuario dueño = service.rotar("vigente");

		assertThat(dueño).isSameAs(usuario);
		assertThat(token.estaRevocado()).isTrue();
		assertThat(token.getRevocadoEn()).isEqualTo(AHORA);
	}

	@Test
	void rotarConTokenInexistenteLanzaSesionInvalida() {
		when(repository.findByHash(any())).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.rotar("desconocido")).isInstanceOf(SesionInvalidaException.class);
	}

	@Test
	void reusoDeUnRefreshRevocadoRevocaTodosLosDelUsuarioYLanzaSesionInvalida() {
		RefreshToken token = new RefreshToken(usuario, RefreshTokenService.hash("usado"),
				AHORA.plusSeconds(60), AHORA.minusSeconds(60));
		token.revocar(AHORA.minusSeconds(30));
		when(repository.findByHash(RefreshTokenService.hash("usado"))).thenReturn(Optional.of(token));

		assertThatThrownBy(() -> service.rotar("usado")).isInstanceOf(SesionInvalidaException.class);

		verify(repository).revocarTodosDelUsuario(usuario.getId(), AHORA);
	}

	@Test
	void rotarConTokenVencidoLanzaSesionInvalidaSinRevocarLaFamilia() {
		RefreshToken token = new RefreshToken(usuario, RefreshTokenService.hash("vencido"),
				AHORA.minusSeconds(1), AHORA.minusSeconds(3600));
		when(repository.findByHash(RefreshTokenService.hash("vencido"))).thenReturn(Optional.of(token));

		assertThatThrownBy(() -> service.rotar("vencido")).isInstanceOf(SesionInvalidaException.class);

		verify(repository, never()).revocarTodosDelUsuario(any(), any());
		assertThat(token.estaRevocado()).isFalse();
	}
}
