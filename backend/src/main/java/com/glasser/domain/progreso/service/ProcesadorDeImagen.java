package com.glasser.domain.progreso.service;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;

import com.glasser.domain.progreso.dto.LimitesProgreso;
import com.glasser.shared.error.FotoDemasiadoGrandeException;
import com.glasser.shared.error.ValidacionException;
import com.glasser.shared.error.ProcesamientoSaturadoException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Valida y normaliza lo que sube el alumno como foto: comprueba la firma de los bytes (no el
 * {@code Content-Type}, que manda el cliente), decodifica con ImageIO, rechaza lados de más de
 * {@link LimitesProgreso#FOTO_LADO_MAX_PX} píxeles y siempre re-codifica a JPEG, lo que descarta todos los
 * metadatos del original (EXIF, GPS). Usa streams en memoria: nada de la foto toca archivos temporales.
 */
@Component
public class ProcesadorDeImagen {

	private static final String MENSAJE_INVALIDA = "El archivo no es una foto válida. Subí una imagen JPEG o PNG.";
	private static final float CALIDAD_JPEG = 0.85f;
	private static final Set<String> FORMATOS = Set.of("jpeg", "png");
	private static final byte[] FIRMA_PNG = { (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n' };

	private final Semaphore cupo;
	private final Duration espera;
	private final long memoriaMax;

	@Autowired
	public ProcesadorDeImagen() {
		this(LimitesProgreso.FOTOS_PROCESANDO_MAX, LimitesProgreso.FOTO_ESPERA_CUPO,
				LimitesProgreso.FOTO_MEMORIA_DECODIFICADA_MAX);
	}

	ProcesadorDeImagen(int simultaneas, Duration espera, long memoriaMax) {
		this.cupo = new Semaphore(simultaneas);
		this.espera = espera;
		this.memoriaMax = memoriaMax;
	}

	/**
	 * Devuelve la foto re-codificada como JPEG. Decodificar reserva memoria proporcional a los píxeles, así que
	 * solo entran {@link LimitesProgreso#FOTOS_PROCESANDO_MAX} a la vez.
	 *
	 * @throws ValidacionException           si no es una imagen JPEG o PNG decodificable, o un lado pasa el tope
	 * @throws FotoDemasiadoGrandeException  si el JPEG resultante pasa el tope de bytes
	 * @throws ProcesamientoSaturadoException si no hay cupo para procesarla tras una espera corta
	 */
	public byte[] normalizar(byte[] contenido) {
		if (!esJpeg(contenido) && !esPng(contenido)) {
			throw new ValidacionException(MENSAJE_INVALIDA);
		}
		adquirirCupo();
		try {
			BufferedImage rgb = decodificar(contenido);
			byte[] jpeg = codificar(rgb);
			if (jpeg.length > LimitesProgreso.FOTO_BYTES_MAX) {
				throw new FotoDemasiadoGrandeException();
			}
			return jpeg;
		}
		finally {
			cupo.release();
		}
	}

	private void adquirirCupo() {
		try {
			if (!cupo.tryAcquire(espera.toMillis(), TimeUnit.MILLISECONDS)) {
				throw new ProcesamientoSaturadoException();
			}
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new ProcesamientoSaturadoException();
		}
	}

	private BufferedImage decodificar(byte[] contenido) {
		try (ImageInputStream in = new MemoryCacheImageInputStream(new ByteArrayInputStream(contenido))) {
			Iterator<ImageReader> lectores = ImageIO.getImageReaders(in);
			if (!lectores.hasNext()) {
				throw new ValidacionException(MENSAJE_INVALIDA);
			}
			ImageReader lector = lectores.next();
			try {
				if (!FORMATOS.contains(lector.getFormatName().toLowerCase())) {
					throw new ValidacionException(MENSAJE_INVALIDA);
				}
				lector.setInput(in, true, true);
				// Las dimensiones se leen del encabezado, antes de reservar memoria para los píxeles.
				int ancho = lector.getWidth(0);
				int alto = lector.getHeight(0);
				if (ancho < 1 || alto < 1) {
					throw new ValidacionException(MENSAJE_INVALIDA);
				}
				if (ancho > LimitesProgreso.FOTO_LADO_MAX_PX || alto > LimitesProgreso.FOTO_LADO_MAX_PX) {
					throw new ValidacionException("La foto es demasiado grande: el máximo es "
							+ LimitesProgreso.FOTO_LADO_MAX_PX + " píxeles por lado.");
				}
				if ((long) ancho * alto * 4 > memoriaMax) {
					throw new ValidacionException("La foto tiene demasiados píxeles. Subí una de hasta 12 megapíxeles.");
				}
				return aRgb(lector.read(0), ancho, alto);
			}
			finally {
				lector.dispose();
			}
		}
		catch (ValidacionException e) {
			throw e;
		}
		catch (IOException | RuntimeException e) {
			throw new ValidacionException(MENSAJE_INVALIDA);
		}
	}

	/** JPEG no tiene transparencia: lo transparente se pinta sobre blanco. */
	private static BufferedImage aRgb(BufferedImage origen, int ancho, int alto) {
		BufferedImage rgb = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = rgb.createGraphics();
		try {
			g.setColor(Color.WHITE);
			g.fillRect(0, 0, ancho, alto);
			g.drawImage(origen, 0, 0, null);
		}
		finally {
			g.dispose();
		}
		return rgb;
	}

	private static byte[] codificar(BufferedImage rgb) {
		ImageWriter escritor = ImageIO.getImageWritersByFormatName("jpeg").next();
		try (ByteArrayOutputStream salida = new ByteArrayOutputStream();
				ImageOutputStream out = new MemoryCacheImageOutputStream(salida)) {
			ImageWriteParam parametros = escritor.getDefaultWriteParam();
			parametros.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
			parametros.setCompressionQuality(CALIDAD_JPEG);
			escritor.setOutput(out);
			// Sin metadatos: el JPEG nuevo no lleva nada del original.
			escritor.write(null, new IIOImage(rgb, null, null), parametros);
			out.flush();
			return salida.toByteArray();
		}
		catch (IOException e) {
			throw new ValidacionException(MENSAJE_INVALIDA);
		}
		finally {
			escritor.dispose();
		}
	}

	private static boolean esJpeg(byte[] b) {
		return b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
	}

	private static boolean esPng(byte[] b) {
		if (b.length < FIRMA_PNG.length) {
			return false;
		}
		for (int i = 0; i < FIRMA_PNG.length; i++) {
			if (b[i] != FIRMA_PNG[i]) {
				return false;
			}
		}
		return true;
	}
}
