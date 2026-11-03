package com.glasser.domain.progreso.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import com.glasser.config.ProgresoProperties;
import com.glasser.domain.progreso.repository.FotoProgresoRepository;
import com.glasser.domain.progreso.storage.AlmacenEnDisco;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BarridoDeFotosHuerfanasTests {

	private static final Instant AHORA = Instant.parse("2026-11-03T12:00:00Z");

	@TempDir
	Path directorio;

	private FotoProgresoRepository fotoRepository;
	private BarridoDeFotosHuerfanas barrido;

	@BeforeEach
	void setUp() {
		ProgresoProperties properties = new ProgresoProperties(directorio, 60, 360);
		fotoRepository = mock(FotoProgresoRepository.class);
		barrido = new BarridoDeFotosHuerfanas(new AlmacenEnDisco(properties), fotoRepository, properties,
				Clock.fixed(AHORA, ZoneOffset.UTC));
	}

	private Path archivo(String nombre, long minutosDeAntiguedad) throws IOException {
		Path ruta = Files.write(directorio.resolve(nombre), new byte[] { 1 });
		Files.setLastModifiedTime(ruta, FileTime.from(AHORA.minusSeconds(minutosDeAntiguedad * 60)));
		return ruta;
	}

	@Test
	void borraLosArchivosViejosSinFilaYNuncaLosQueTienenFila() throws IOException {
		UUID huerfano = UUID.randomUUID();
		UUID conFila = UUID.randomUUID();
		Path rutaHuerfano = archivo(huerfano + ".jpg", 120);
		Path rutaConFila = archivo(conFila + ".jpg", 120);
		when(fotoRepository.archivosConFila(anyCollection())).thenReturn(List.of(conFila));

		int borrados = barrido.barrer();

		assertThat(borrados).isEqualTo(1);
		assertThat(rutaHuerfano).doesNotExist();
		assertThat(rutaConFila).exists();
	}

	@Test
	void noTocaLosArchivosRecientesAunqueNoTenganFilaPorqueUnaSubidaEnCursoTodaviaNoInsertoLaSuya() throws IOException {
		Path reciente = archivo(UUID.randomUUID() + ".jpg", 5);
		Path temporalReciente = archivo("subida-123.tmp", 5);

		assertThat(barrido.barrer()).isZero();

		assertThat(reciente).exists();
		assertThat(temporalReciente).exists();
	}

	@Test
	void borraLosTemporalesDeSubidaViejos() throws IOException {
		Path temporalViejo = archivo("subida-987.tmp", 180);

		assertThat(barrido.barrer()).isEqualTo(1);

		assertThat(temporalViejo).doesNotExist();
	}

	@Test
	void ignoraLosArchivosQueNoSonDeLasFotos() throws IOException {
		Path ajeno = archivo("notas.txt", 500);
		Path jpgSinUuid = archivo("foto.jpg", 500);

		assertThat(barrido.barrer()).isZero();

		assertThat(ajeno).exists();
		assertThat(jpgSinUuid).exists();
	}

	@Test
	void sinDirectorioNoHaceNada() {
		ProgresoProperties properties = new ProgresoProperties(directorio.resolve("no-existe"), 60, 360);
		BarridoDeFotosHuerfanas sinCarpeta = new BarridoDeFotosHuerfanas(new AlmacenEnDisco(properties),
				fotoRepository, properties, Clock.fixed(AHORA, ZoneOffset.UTC));

		assertThat(sinCarpeta.barrer()).isZero();
	}
}
