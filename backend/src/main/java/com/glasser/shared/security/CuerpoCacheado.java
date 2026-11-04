package com.glasser.shared.security;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

/**
 * Request con el cuerpo ya leído en memoria, para poder mirarlo (el email del login) y que el resto de la cadena
 * lo lea igual. Solo se usa después de {@link LimiteDeCuerpoFilter}, que garantiza un {@code Content-Length}
 * de 256 KB como máximo.
 */
class CuerpoCacheado extends HttpServletRequestWrapper {

	private final byte[] cuerpo;

	CuerpoCacheado(HttpServletRequest request, byte[] cuerpo) {
		super(request);
		this.cuerpo = cuerpo;
	}

	byte[] cuerpo() {
		return cuerpo;
	}

	@Override
	public ServletInputStream getInputStream() {
		ByteArrayInputStream origen = new ByteArrayInputStream(cuerpo);
		return new ServletInputStream() {
			@Override
			public int read() {
				return origen.read();
			}

			@Override
			public int read(byte[] destino, int desde, int largo) {
				return origen.read(destino, desde, largo);
			}

			@Override
			public boolean isFinished() {
				return origen.available() == 0;
			}

			@Override
			public boolean isReady() {
				return true;
			}

			@Override
			public void setReadListener(ReadListener listener) {
				throw new UnsupportedOperationException("El cuerpo ya está en memoria.");
			}
		};
	}

	@Override
	public BufferedReader getReader() {
		String codificacion = getCharacterEncoding();
		Charset charset = codificacion == null ? StandardCharsets.UTF_8 : Charset.forName(codificacion);
		return new BufferedReader(new InputStreamReader(getInputStream(), charset));
	}

	@Override
	public int getContentLength() {
		return cuerpo.length;
	}

	@Override
	public long getContentLengthLong() {
		return cuerpo.length;
	}
}
