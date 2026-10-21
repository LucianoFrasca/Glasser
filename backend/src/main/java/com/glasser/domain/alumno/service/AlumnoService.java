package com.glasser.domain.alumno.service;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.alumno.dto.AltaAlumnoRequest;
import com.glasser.domain.alumno.dto.AltaAlumnoResponse;
import com.glasser.domain.alumno.dto.AlumnoResponse;
import com.glasser.domain.alumno.dto.EditarAlumnoRequest;
import com.glasser.domain.alumno.entity.Alumno;
import com.glasser.domain.alumno.entity.RestriccionAlumno;
import com.glasser.domain.alumno.repository.AlumnoRepository;
import com.glasser.domain.alumno.repository.RestriccionAlumnoRepository;
import com.glasser.domain.auth.entity.Coach;
import com.glasser.domain.auth.entity.Rol;
import com.glasser.domain.auth.entity.Usuario;
import com.glasser.domain.auth.repository.CoachRepository;
import com.glasser.domain.auth.repository.RefreshTokenRepository;
import com.glasser.domain.auth.repository.UsuarioRepository;
import com.glasser.shared.error.ConsentimientoYaAceptadoException;
import com.glasser.shared.error.EmailEnUsoException;
import com.glasser.shared.error.RecursoNoEncontradoException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AlumnoService {

	/** Nombre que Postgres le da por defecto al UNIQUE de {@code usuario.email} (sin nombre explícito). */
	private static final String CONSTRAINT_EMAIL_UNICO = "usuario_email_key";

	/** Bytes de aleatoriedad de la contraseña provisoria: en base64url da exactamente 16 caracteres. */
	private static final int BYTES_PASSWORD_PROVISORIA = 12;

	private final AlumnoRepository alumnoRepository;
	private final RestriccionAlumnoRepository restriccionAlumnoRepository;
	private final UsuarioRepository usuarioRepository;
	private final CoachRepository coachRepository;
	private final RefreshTokenRepository refreshTokenRepository;
	private final PasswordEncoder passwordEncoder;
	private final Clock clock;
	private final SecureRandom random = new SecureRandom();

	public AlumnoService(AlumnoRepository alumnoRepository, RestriccionAlumnoRepository restriccionAlumnoRepository,
			UsuarioRepository usuarioRepository, CoachRepository coachRepository,
			RefreshTokenRepository refreshTokenRepository, PasswordEncoder passwordEncoder, Clock clock) {
		this.alumnoRepository = alumnoRepository;
		this.restriccionAlumnoRepository = restriccionAlumnoRepository;
		this.usuarioRepository = usuarioRepository;
		this.coachRepository = coachRepository;
		this.refreshTokenRepository = refreshTokenRepository;
		this.passwordEncoder = passwordEncoder;
		this.clock = clock;
	}

	/**
	 * Da de alta al alumno con rol ALUMNO (fijo) y lo invita: genera una contraseña provisoria
	 * aleatoria, la hashea y la devuelve en claro una única vez en la respuesta. No hay envío de
	 * email en el MVP (D-20); el coach se la pasa por fuera de la app.
	 */
	@Transactional
	public AltaAlumnoResponse altaEInvitacion(UUID coachId, AltaAlumnoRequest request) {
		Coach coach = coachRepository.findById(coachId).orElseThrow(RecursoNoEncontradoException::new);
		String email = request.email().trim();
		if (usuarioRepository.findByEmail(email).isPresent()) {
			throw new EmailEnUsoException();
		}
		String passwordProvisoria = generarPasswordProvisoria();
		Usuario usuario = new Usuario(email, passwordEncoder.encode(passwordProvisoria), Rol.ALUMNO,
				request.nombre().trim(), clock.instant());
		try {
			usuarioRepository.saveAndFlush(usuario);
		}
		catch (DataIntegrityViolationException e) {
			// Mismo criterio que registrarCoach: solo el UNIQUE de email significa "email en uso".
			if (!esViolacionDelUniqueDeEmail(e)) {
				throw e;
			}
			throw new EmailEnUsoException();
		}
		Alumno alumno = new Alumno(usuario, coach, clock.instant());
		alumnoRepository.save(alumno);
		guardarRestricciones(alumno, request.restriccionesSalud());
		return new AltaAlumnoResponse(alumno.getId(), usuario.getNombre(), usuario.getEmail(), alumno.getEstado(),
				passwordProvisoria);
	}

	@Transactional(readOnly = true)
	public List<AlumnoResponse> listar(UUID coachId) {
		return alumnoRepository.findAllByCoachId(coachId).stream().map(this::aResponse).toList();
	}

	@Transactional(readOnly = true)
	public AlumnoResponse detalle(UUID coachId, UUID alumnoId) {
		return aResponse(alumnoDelCoach(coachId, alumnoId));
	}

	@Transactional
	public AlumnoResponse editar(UUID coachId, UUID alumnoId, EditarAlumnoRequest request) {
		Alumno alumno = alumnoDelCoach(coachId, alumnoId);
		guardarRestricciones(alumno, request.restriccionesSalud());
		return aResponse(alumno);
	}

	@Transactional
	public AlumnoResponse pausar(UUID coachId, UUID alumnoId) {
		Alumno alumno = alumnoDelCoach(coachId, alumnoId);
		alumno.pausar();
		return aResponse(alumno);
	}

	@Transactional
	public AlumnoResponse reactivar(UUID coachId, UUID alumnoId) {
		Alumno alumno = alumnoDelCoach(coachId, alumnoId);
		alumno.reactivar();
		return aResponse(alumno);
	}

	/**
	 * Baja lógica: el alumno pasa a BAJA, nunca se borra la fila. Además revoca todos los refresh
	 * tokens vigentes de su usuario, para que no pueda renovar la sesión; el acceso ya emitido expira
	 * solo (RNF, access token de vida corta). Pausar no hace esto: es una pausa temporal y el alumno
	 * sigue pudiendo loguearse y usar la app.
	 */
	@Transactional
	public void baja(UUID coachId, UUID alumnoId) {
		Alumno alumno = alumnoDelCoach(coachId, alumnoId);
		alumno.darDeBaja();
		refreshTokenRepository.revocarTodosDelUsuario(alumno.getUsuario().getId(), clock.instant());
	}

	/**
	 * El alumno sale del claim {@code alumnoId} del propio token, nunca de un parámetro del cliente.
	 * Inmutable de verdad (RNF-27): el UPDATE es condicional en la base
	 * ({@link AlumnoRepository#marcarConsentimientoAceptado}), así que dos requests concurrentes
	 * (ej. reintentos del outbox) nunca pueden pisarse. Si ya había consentimiento, 0 filas afectadas
	 * y se lanza {@link ConsentimientoYaAceptadoException} (409).
	 */
	@Transactional
	public AlumnoResponse aceptarConsentimiento(UUID alumnoId) {
		if (alumnoRepository.findById(alumnoId).isEmpty()) {
			throw new RecursoNoEncontradoException();
		}
		int filasAfectadas = alumnoRepository.marcarConsentimientoAceptado(alumnoId, clock.instant());
		if (filasAfectadas == 0) {
			throw new ConsentimientoYaAceptadoException();
		}
		Alumno alumno = alumnoRepository.findById(alumnoId).orElseThrow(RecursoNoEncontradoException::new);
		return aResponse(alumno);
	}

	private Alumno alumnoDelCoach(UUID coachId, UUID alumnoId) {
		return alumnoRepository.findByIdAndCoachId(alumnoId, coachId).orElseThrow(RecursoNoEncontradoException::new);
	}

	private static boolean esViolacionDelUniqueDeEmail(DataIntegrityViolationException e) {
		return e.getCause() instanceof ConstraintViolationException cve
				&& CONSTRAINT_EMAIL_UNICO.equals(cve.getConstraintName());
	}

	private static String restriccionesLimpias(String restricciones) {
		if (restricciones == null || restricciones.isBlank()) {
			return null;
		}
		return restricciones.trim();
	}

	/**
	 * Persiste las restricciones en su tabla separada (D-25, RNF-14): reemplaza el texto vigente si ya
	 * había una fila, la crea si no había, o la borra si el request llega vacío.
	 */
	private void guardarRestricciones(Alumno alumno, String restriccionesRequest) {
		String restricciones = restriccionesLimpias(restriccionesRequest);
		Optional<RestriccionAlumno> existente = restriccionAlumnoRepository.findByAlumnoId(alumno.getId());
		if (restricciones == null) {
			existente.ifPresent(restriccionAlumnoRepository::delete);
			return;
		}
		if (existente.isPresent()) {
			existente.get().actualizarTexto(restricciones);
		}
		else {
			restriccionAlumnoRepository.save(new RestriccionAlumno(alumno, restricciones, clock.instant()));
		}
	}

	private String generarPasswordProvisoria() {
		byte[] bytes = new byte[BYTES_PASSWORD_PROVISORIA];
		random.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	/**
	 * Las restricciones de salud solo se exponen por API cuando el alumno ya dio su consentimiento
	 * (D-25): el coach puede haberlas cargado antes, pero no se devuelven hasta entonces.
	 */
	private AlumnoResponse aResponse(Alumno alumno) {
		Usuario usuario = alumno.getUsuario();
		String restricciones = alumno.getConsentimientoEn() != null
				? restriccionAlumnoRepository.findByAlumnoId(alumno.getId()).map(RestriccionAlumno::getTexto)
						.orElse(null)
				: null;
		return new AlumnoResponse(alumno.getId(), usuario.getNombre(), usuario.getEmail(), alumno.getEstado(),
				restricciones, alumno.getConsentimientoEn(), alumno.getCreadoEn());
	}
}
