package com.glasser.domain.progreso.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import javax.imageio.ImageIO;

import com.glasser.domain.progreso.dto.LimitesProgreso;
import com.glasser.shared.error.ProcesamientoSaturadoException;
import com.glasser.shared.error.ValidacionException;
import org.junit.jupiter.api.Test;

/** Validación y normalización de la foto: firma real, tope de píxeles y re-codificación a JPEG sin metadatos. */
class ProgresoImagenTests {

	private final ProcesadorDeImagen procesador = new ProcesadorDeImagen();

	static byte[] imagen(String formato, int ancho, int alto, int tipo) throws IOException {
		BufferedImage img = new BufferedImage(ancho, alto, tipo);
		for (int x = 0; x < ancho; x++) {
			img.setRGB(x, 0, 0xFF3366CC);
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(img, formato, out);
		return out.toByteArray();
	}

	private static BufferedImage leer(byte[] bytes) throws IOException {
		return ImageIO.read(new ByteArrayInputStream(bytes));
	}

	@Test
	void sinCupoParaProcesarResponde503DespuesDeUnaEsperaCorta() throws IOException {
		ProcesadorDeImagen sinCupo = new ProcesadorDeImagen(0, Duration.ofMillis(10),
				LimitesProgreso.FOTO_MEMORIA_DECODIFICADA_MAX);

		assertThatThrownBy(() -> sinCupo.normalizar(imagen("jpg", 40, 30, BufferedImage.TYPE_INT_RGB)))
				.isInstanceOf(ProcesamientoSaturadoException.class);
	}

	@Test
	void unaImagenQuePasaElPresupuestoDeMemoriaSeRechazaAntesDeDecodificarYDevuelveElCupo() throws IOException {
		ProcesadorDeImagen justo = new ProcesadorDeImagen(1, Duration.ofMillis(10), 40L * 30 * 4 - 1);
		byte[] imagen = imagen("png", 40, 30, BufferedImage.TYPE_INT_RGB);

		assertThatThrownBy(() -> justo.normalizar(imagen)).isInstanceOf(ValidacionException.class)
				.hasMessageContaining("píxeles");
		// Si el cupo no se hubiera devuelto, el segundo intento respondería 503 en lugar de 400.
		assertThatThrownBy(() -> justo.normalizar(imagen)).isInstanceOf(ValidacionException.class);
	}

	@Test
	void unaImagenDentroDelPresupuestoDeMemoriaSeAcepta() throws IOException {
		ProcesadorDeImagen justo = new ProcesadorDeImagen(1, Duration.ofMillis(10), 40L * 30 * 4);

		assertThat(justo.normalizar(imagen("png", 40, 30, BufferedImage.TYPE_INT_RGB))).isNotEmpty();
	}

	@Test
	void unJpegValidoSeReCodificaComoJpegConLasMismasDimensiones() throws IOException {
		byte[] salida = procesador.normalizar(imagen("jpg", 40, 30, BufferedImage.TYPE_INT_RGB));

		assertThat(salida[0] & 0xFF).isEqualTo(0xFF);
		assertThat(salida[1] & 0xFF).isEqualTo(0xD8);
		BufferedImage leida = leer(salida);
		assertThat(leida.getWidth()).isEqualTo(40);
		assertThat(leida.getHeight()).isEqualTo(30);
	}

	@Test
	void unPngConTransparenciaSeConvierteAJpegSinFallar() throws IOException {
		byte[] salida = procesador.normalizar(imagen("png", 20, 20, BufferedImage.TYPE_INT_ARGB));

		assertThat(salida[0] & 0xFF).isEqualTo(0xFF);
		assertThat(salida[1] & 0xFF).isEqualTo(0xD8);
		assertThat(leer(salida).getWidth()).isEqualTo(20);
	}

	@Test
	void laReCodificacionDescartaLosMetadatosDelOriginalComoElExifYElGps() throws IOException {
		byte[] conComentario = jpegConSegmentoApp1(imagen("jpg", 16, 16, BufferedImage.TYPE_INT_RGB),
				"Exif\0\0GPS-LAT-34.6 LON-58.4");
		assertThat(new String(conComentario, StandardCharsets.ISO_8859_1)).contains("GPS-LAT");

		byte[] salida = procesador.normalizar(conComentario);

		assertThat(new String(salida, StandardCharsets.ISO_8859_1)).doesNotContain("GPS-LAT").doesNotContain("Exif");
	}

	/** Inserta un segmento APP1 (donde va el EXIF) justo después del SOI. */
	private static byte[] jpegConSegmentoApp1(byte[] jpeg, String contenido) {
		byte[] datos = contenido.getBytes(StandardCharsets.ISO_8859_1);
		int largo = datos.length + 2;
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.write(jpeg, 0, 2);
		out.write(0xFF);
		out.write(0xE1);
		out.write(largo >> 8);
		out.write(largo & 0xFF);
		out.write(datos, 0, datos.length);
		out.write(jpeg, 2, jpeg.length - 2);
		return out.toByteArray();
	}

	@Test
	void unArchivoQueNoEsImagenSeRechazaAunqueElClienteDigaQueEsJpeg() {
		byte[] texto = "esto no es una imagen".getBytes(StandardCharsets.UTF_8);

		assertThatThrownBy(() -> procesador.normalizar(texto)).isInstanceOf(ValidacionException.class);
	}

	@Test
	void unGifSeRechazaPorSuFirmaAunqueImageIOPuedaLeerlo() throws IOException {
		byte[] gif = imagen("gif", 10, 10, BufferedImage.TYPE_INT_RGB);

		assertThatThrownBy(() -> procesador.normalizar(gif)).isInstanceOf(ValidacionException.class);
	}

	@Test
	void unJpegTruncadoOCorruptoSeRechazaConValidacion() throws IOException {
		byte[] jpeg = imagen("jpg", 200, 200, BufferedImage.TYPE_INT_RGB);
		byte[] truncado = java.util.Arrays.copyOf(jpeg, 30);

		assertThatThrownBy(() -> procesador.normalizar(truncado)).isInstanceOf(ValidacionException.class);
	}

	@Test
	void unArchivoVacioOMuyCortoSeRechaza() {
		assertThatThrownBy(() -> procesador.normalizar(new byte[0])).isInstanceOf(ValidacionException.class);
		assertThatThrownBy(() -> procesador.normalizar(new byte[] { (byte) 0xFF, (byte) 0xD8 }))
				.isInstanceOf(ValidacionException.class);
	}

	@Test
	void unLadoDeMasDe4000PixelesSeRechazaAntesDeDecodificarLosPixeles() throws IOException {
		byte[] ancha = imagen("png", LimitesProgreso.FOTO_LADO_MAX_PX + 1, 2, BufferedImage.TYPE_BYTE_GRAY);
		byte[] alta = imagen("png", 2, LimitesProgreso.FOTO_LADO_MAX_PX + 1, BufferedImage.TYPE_BYTE_GRAY);

		assertThatThrownBy(() -> procesador.normalizar(ancha)).isInstanceOf(ValidacionException.class)
				.hasMessageContaining("4000");
		assertThatThrownBy(() -> procesador.normalizar(alta)).isInstanceOf(ValidacionException.class);
	}

	@Test
	void unLadoDeExactamente4000PixelesSeAcepta() throws IOException {
		byte[] justa = imagen("png", LimitesProgreso.FOTO_LADO_MAX_PX, 2, BufferedImage.TYPE_BYTE_GRAY);

		assertThat(leer(procesador.normalizar(justa)).getWidth()).isEqualTo(LimitesProgreso.FOTO_LADO_MAX_PX);
	}
}
