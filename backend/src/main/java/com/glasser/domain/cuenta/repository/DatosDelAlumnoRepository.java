package com.glasser.domain.cuenta.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.glasser.domain.cuenta.dto.AlertaExportada;
import com.glasser.domain.cuenta.dto.AlimentoExportado;
import com.glasser.domain.cuenta.dto.ComidaPlanificadaExportada;
import com.glasser.domain.cuenta.dto.DiaPlanExportado;
import com.glasser.domain.cuenta.dto.DiaRutinaExportado;
import com.glasser.domain.cuenta.dto.EjercicioRutinaExportado;
import com.glasser.domain.cuenta.dto.EntrenamientoExportado;
import com.glasser.domain.cuenta.dto.EventoActividadExportado;
import com.glasser.domain.cuenta.dto.PesoExportado;
import com.glasser.domain.cuenta.dto.PlanExportado;
import com.glasser.domain.cuenta.dto.ResumenSemanalExportado;
import com.glasser.domain.cuenta.dto.RutinaExportada;
import com.glasser.domain.cuenta.dto.SerieExportada;
import com.glasser.domain.cuenta.dto.VersionPlanExportada;
import com.glasser.domain.cuenta.dto.VersionRutinaExportada;
import com.glasser.domain.nutricion.dto.MacrosResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * Lecturas de exportación y borrado de la cuenta del alumno (RNF-29). Toda consulta filtra por el
 * {@code alumnoId} que llega del token. Son consultas de solo lectura sobre muchas tablas, armadas con SQL
 * directo y no con entidades para no cargar grafos enteros en memoria.
 */
@Repository
public class DatosDelAlumnoRepository {

	private final JdbcTemplate jdbc;

	public DatosDelAlumnoRepository(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** Un hijo con el id de su padre, para agrupar filas de una consulta plana. */
	private record Hijo<T>(UUID padreId, T valor) {
	}

	public Optional<RutinaExportada> rutina(UUID alumnoId) {
		List<Instant> cabecera = jdbc.query("SELECT creado_en FROM rutina WHERE alumno_id = ?",
				(rs, n) -> instante(rs, "creado_en"), alumnoId);
		if (cabecera.isEmpty()) {
			return Optional.empty();
		}
		Map<UUID, List<EjercicioRutinaExportado>> ejercicios = agrupar("""
				SELECT er.dia_rutina_id AS padre, e.nombre AS ejercicio, er.orden, er.series, er.repeticiones_min,
				       er.repeticiones_max, er.descanso_segundos, er.carga_sugerida_kg, er.pide_rir, er.nota
				FROM ejercicio_rutina er
				JOIN ejercicio e ON e.id = er.ejercicio_id
				JOIN dia_rutina d ON d.id = er.dia_rutina_id
				JOIN version_rutina v ON v.id = d.version_rutina_id
				JOIN rutina r ON r.id = v.rutina_id
				WHERE r.alumno_id = ?
				ORDER BY er.orden
				""", (rs, n) -> new Hijo<>(rs.getObject("padre", UUID.class),
				new EjercicioRutinaExportado(rs.getString("ejercicio"), rs.getInt("orden"), rs.getInt("series"),
						rs.getInt("repeticiones_min"), rs.getInt("repeticiones_max"), rs.getInt("descanso_segundos"),
						rs.getBigDecimal("carga_sugerida_kg"), rs.getBoolean("pide_rir"), rs.getString("nota"))),
				alumnoId);
		Map<UUID, List<DiaRutinaExportado>> dias = agrupar("""
				SELECT d.id, d.version_rutina_id AS padre, d.nombre, d.orden
				FROM dia_rutina d
				JOIN version_rutina v ON v.id = d.version_rutina_id
				JOIN rutina r ON r.id = v.rutina_id
				WHERE r.alumno_id = ?
				ORDER BY d.orden
				""", (rs, n) -> new Hijo<>(rs.getObject("padre", UUID.class),
				new DiaRutinaExportado(rs.getString("nombre"), rs.getInt("orden"),
						ejercicios.getOrDefault(rs.getObject("id", UUID.class), List.of()))),
				alumnoId);
		List<VersionRutinaExportada> versiones = jdbc.query("""
				SELECT v.id, v.numero, v.fecha_inicio, v.fecha_fin
				FROM version_rutina v JOIN rutina r ON r.id = v.rutina_id
				WHERE r.alumno_id = ?
				ORDER BY v.numero
				""", (rs, n) -> new VersionRutinaExportada(rs.getInt("numero"), instante(rs, "fecha_inicio"),
				instante(rs, "fecha_fin"), dias.getOrDefault(rs.getObject("id", UUID.class), List.of())), alumnoId);
		return Optional.of(new RutinaExportada(cabecera.get(0), versiones));
	}

	public Optional<PlanExportado> plan(UUID alumnoId) {
		List<Instant> cabecera = jdbc.query("SELECT creado_en FROM plan_alimentacion WHERE alumno_id = ?",
				(rs, n) -> instante(rs, "creado_en"), alumnoId);
		if (cabecera.isEmpty()) {
			return Optional.empty();
		}
		Map<UUID, List<AlimentoExportado>> alimentos = agrupar("""
				SELECT ap.comida_planificada_id AS padre, a.nombre AS alimento, p.descripcion AS porcion, ap.cantidad,
				       p.kcal, p.proteinas, p.carbohidratos, p.grasas
				FROM alimento_planificado_comida ap
				JOIN alimento a ON a.id = ap.alimento_id
				JOIN porcion_alimento p ON p.id = ap.porcion_id
				JOIN comida_planificada c ON c.id = ap.comida_planificada_id
				JOIN dia_plan d ON d.id = c.dia_plan_id
				JOIN version_plan v ON v.id = d.version_plan_id
				JOIN plan_alimentacion pl ON pl.id = v.plan_id
				WHERE pl.alumno_id = ?
				ORDER BY ap.orden
				""", (rs, n) -> new Hijo<>(rs.getObject("padre", UUID.class), linea(rs).aExportado()), alumnoId);
		Map<UUID, List<ComidaPlanificadaExportada>> comidas = agrupar("""
				SELECT c.id, c.dia_plan_id AS padre, c.nombre, c.orden
				FROM comida_planificada c
				JOIN dia_plan d ON d.id = c.dia_plan_id
				JOIN version_plan v ON v.id = d.version_plan_id
				JOIN plan_alimentacion pl ON pl.id = v.plan_id
				WHERE pl.alumno_id = ?
				ORDER BY c.orden
				""", (rs, n) -> new Hijo<>(rs.getObject("padre", UUID.class),
				new ComidaPlanificadaExportada(rs.getString("nombre"), rs.getInt("orden"),
						alimentos.getOrDefault(rs.getObject("id", UUID.class), List.of()))),
				alumnoId);
		Map<UUID, List<DiaPlanExportado>> dias = agrupar("""
				SELECT d.id, d.version_plan_id AS padre, d.dia_semana, d.kcal, d.proteinas, d.carbohidratos, d.grasas
				FROM dia_plan d
				JOIN version_plan v ON v.id = d.version_plan_id
				JOIN plan_alimentacion pl ON pl.id = v.plan_id
				WHERE pl.alumno_id = ?
				ORDER BY CASE d.dia_semana WHEN 'LUNES' THEN 1 WHEN 'MARTES' THEN 2 WHEN 'MIERCOLES' THEN 3
				         WHEN 'JUEVES' THEN 4 WHEN 'VIERNES' THEN 5 WHEN 'SABADO' THEN 6 ELSE 7 END
				""", (rs, n) -> new Hijo<>(rs.getObject("padre", UUID.class),
				new DiaPlanExportado(rs.getString("dia_semana"),
						new MacrosResponse(rs.getBigDecimal("kcal"), rs.getBigDecimal("proteinas"),
								rs.getBigDecimal("carbohidratos"), rs.getBigDecimal("grasas")),
						comidas.getOrDefault(rs.getObject("id", UUID.class), List.of()))),
				alumnoId);
		List<VersionPlanExportada> versiones = jdbc.query("""
				SELECT v.id, v.numero, v.fecha_inicio, v.fecha_fin
				FROM version_plan v JOIN plan_alimentacion pl ON pl.id = v.plan_id
				WHERE pl.alumno_id = ?
				ORDER BY v.numero
				""", (rs, n) -> new VersionPlanExportada(rs.getInt("numero"), instante(rs, "fecha_inicio"),
				instante(rs, "fecha_fin"), dias.getOrDefault(rs.getObject("id", UUID.class), List.of())), alumnoId);
		return Optional.of(new PlanExportado(cabecera.get(0), versiones));
	}

	public List<EntrenamientoExportado> entrenamientos(UUID alumnoId) {
		Map<UUID, List<SerieExportada>> series = agrupar("""
				SELECT s.entrenamiento_id AS padre, s.orden, e.nombre AS ejercicio, s.peso_kg, s.repeticiones, s.rir,
				       s.realizada_en
				FROM serie_realizada s
				JOIN ejercicio e ON e.id = s.ejercicio_id
				JOIN entrenamiento_realizado t ON t.id = s.entrenamiento_id
				WHERE t.alumno_id = ?
				ORDER BY s.orden
				""", (rs, n) -> new Hijo<>(rs.getObject("padre", UUID.class),
				new SerieExportada(rs.getInt("orden"), rs.getString("ejercicio"), rs.getBigDecimal("peso_kg"),
						rs.getInt("repeticiones"), rs.getObject("rir", Integer.class), instante(rs, "realizada_en"))),
				alumnoId);
		return jdbc.query("""
				SELECT t.id, d.nombre AS dia, v.numero, t.estado, t.iniciado_en, t.finalizado_en
				FROM entrenamiento_realizado t
				JOIN dia_rutina d ON d.id = t.dia_rutina_id
				JOIN version_rutina v ON v.id = t.version_rutina_id
				WHERE t.alumno_id = ?
				ORDER BY t.iniciado_en
				""", (rs, n) -> {
			UUID id = rs.getObject("id", UUID.class);
			return new EntrenamientoExportado(id, rs.getString("dia"), rs.getInt("numero"), rs.getString("estado"),
					instante(rs, "iniciado_en"), instante(rs, "finalizado_en"), series.getOrDefault(id, List.of()));
		}, alumnoId);
	}

	public List<RegistroComidaGuardado> registrosDeComida(UUID alumnoId) {
		return jdbc.query("""
				SELECT r.id, r.fecha, c.nombre AS comida, r.modalidad, l.descripcion
				FROM registro_comida r
				JOIN comida_planificada c ON c.id = r.comida_planificada_id
				LEFT JOIN registro_libre_comida l ON l.registro_comida_id = r.id
				WHERE r.alumno_id = ?
				ORDER BY r.fecha, r.creado_en
				""", (rs, n) -> new RegistroComidaGuardado(rs.getObject("id", UUID.class),
				rs.getObject("fecha", LocalDate.class), rs.getString("comida"), rs.getString("modalidad"),
				rs.getString("descripcion")), alumnoId);
	}

	/**
	 * Alimentos de cada registro, por id de registro. Un EDITADO o REEMPLAZADO guarda lo que se comió; un
	 * PLAN_COMPLETO no guarda alimentos (lo consumido es lo planificado) y se toman los de su comida. Un LIBRE no
	 * tiene alimentos.
	 */
	public Map<UUID, List<LineaDeAlimento>> alimentosDeRegistros(UUID alumnoId) {
		List<Hijo<LineaDeAlimento>> filas = jdbc.query("""
				SELECT ac.registro_comida_id AS padre, ac.orden, a.nombre AS alimento, p.descripcion AS porcion,
				       ac.cantidad, p.kcal, p.proteinas, p.carbohidratos, p.grasas
				FROM alimento_consumido ac
				JOIN registro_comida r ON r.id = ac.registro_comida_id
				JOIN alimento a ON a.id = ac.alimento_id
				JOIN porcion_alimento p ON p.id = ac.porcion_id
				WHERE r.alumno_id = ?
				UNION ALL
				SELECT r.id, ap.orden, a.nombre, p.descripcion, ap.cantidad, p.kcal, p.proteinas, p.carbohidratos,
				       p.grasas
				FROM registro_comida r
				JOIN alimento_planificado_comida ap ON ap.comida_planificada_id = r.comida_planificada_id
				JOIN alimento a ON a.id = ap.alimento_id
				JOIN porcion_alimento p ON p.id = ap.porcion_id
				WHERE r.alumno_id = ? AND r.modalidad = 'PLAN_COMPLETO'
				ORDER BY padre, orden
				""", (rs, n) -> new Hijo<>(rs.getObject("padre", UUID.class), linea(rs)), alumnoId, alumnoId);
		Map<UUID, List<LineaDeAlimento>> porRegistro = new LinkedHashMap<>();
		filas.forEach(f -> porRegistro.computeIfAbsent(f.padreId(), k -> new ArrayList<>()).add(f.valor()));
		return porRegistro;
	}

	public List<PesoExportado> pesos(UUID alumnoId) {
		return jdbc.query("SELECT fecha, kg FROM registro_peso WHERE alumno_id = ? ORDER BY fecha",
				(rs, n) -> new PesoExportado(rs.getObject("fecha", LocalDate.class), rs.getBigDecimal("kg")), alumnoId);
	}

	/** Los nombres de archivo de las fotos del alumno (las fotos mismas no se leen). */
	public List<UUID> archivosDeFotos(UUID alumnoId) {
		return jdbc.query("SELECT archivo FROM foto_progreso WHERE alumno_id = ? ORDER BY fecha, creado_en",
				(rs, n) -> rs.getObject("archivo", UUID.class), alumnoId);
	}

	public List<EventoActividadExportado> eventosDeActividad(UUID alumnoId) {
		return jdbc.query("""
				SELECT tipo, ocurrido_en, fecha_local FROM evento_actividad
				WHERE alumno_id = ? ORDER BY ocurrido_en
				""", (rs, n) -> new EventoActividadExportado(rs.getString("tipo"), instante(rs, "ocurrido_en"),
				rs.getObject("fecha_local", LocalDate.class)), alumnoId);
	}

	public List<AlertaExportada> alertas(UUID alumnoId) {
		return jdbc.query("""
				SELECT tipo, semana_inicio, estado, creada_en, vista_en, valor FROM alerta_inactividad
				WHERE alumno_id = ? ORDER BY semana_inicio, creada_en
				""", (rs, n) -> new AlertaExportada(rs.getString("tipo"), rs.getObject("semana_inicio", LocalDate.class),
				rs.getString("estado"), instante(rs, "creada_en"), instante(rs, "vista_en"),
				rs.getObject("valor", Integer.class)), alumnoId);
	}

	public List<ResumenSemanalExportado> resumenesSemanales(UUID alumnoId) {
		return jdbc.query("""
				SELECT semana_inicio, entrenamientos, series, volumen_kg, comidas_registradas, comidas_asignadas,
				       racha_al_cierre, calculado_en
				FROM resumen_semanal WHERE alumno_id = ? ORDER BY semana_inicio
				""", (rs, n) -> new ResumenSemanalExportado(rs.getObject("semana_inicio", LocalDate.class),
				rs.getInt("entrenamientos"), rs.getInt("series"), rs.getBigDecimal("volumen_kg"),
				rs.getInt("comidas_registradas"), rs.getInt("comidas_asignadas"), rs.getInt("racha_al_cierre"),
				instante(rs, "calculado_en")), alumnoId);
	}

	/**
	 * Borra al alumno y todos sus datos con la función {@code eliminar_datos_alumno} (V14). Tiene que correr
	 * dentro de la transacción del llamador: si falla, se revierte todo.
	 */
	public void eliminarDatos(UUID alumnoId) {
		jdbc.queryForObject("SELECT eliminar_datos_alumno(?)::text", String.class, alumnoId);
	}

	private <T> Map<UUID, List<T>> agrupar(String sql, RowMapper<Hijo<T>> mapper,
			Object... args) {
		Map<UUID, List<T>> porPadre = new LinkedHashMap<>();
		for (Hijo<T> hijo : jdbc.query(sql, mapper, args)) {
			porPadre.computeIfAbsent(hijo.padreId(), k -> new ArrayList<>()).add(hijo.valor());
		}
		return porPadre;
	}

	private static LineaDeAlimento linea(ResultSet rs) throws SQLException {
		return new LineaDeAlimento(rs.getString("alimento"), rs.getString("porcion"), rs.getBigDecimal("cantidad"),
				rs.getBigDecimal("kcal"), rs.getBigDecimal("proteinas"), rs.getBigDecimal("carbohidratos"),
				rs.getBigDecimal("grasas"));
	}

	private static Instant instante(ResultSet rs, String columna) throws SQLException {
		OffsetDateTime valor = rs.getObject(columna, OffsetDateTime.class);
		return valor == null ? null : valor.toInstant();
	}
}
