-- Parte RNF-29 (eliminacion de la cuenta del alumno): borra al alumno y todo lo que registro o se le armo.
-- Las tablas historicas (V5, V8, V9, V11, V13) rechazan DELETE con triggers de inmutabilidad. Esos triggers no
-- se tocan: la funcion los deshabilita con ALTER TABLE ... DISABLE TRIGGER, borra y los vuelve a habilitar. Todo
-- ocurre en la transaccion del llamador (el DDL de PostgreSQL es transaccional), asi que si algo falla se revierte
-- el borrado y tambien los DISABLE: ninguna sesion ve nunca un trigger apagado, porque el cambio no se confirma
-- hasta que ya esta vuelto a habilitar.
--
-- SECURITY DEFINER: corre con los privilegios de quien aplica la migracion, que es dueño de las tablas (hace falta
-- para ALTER TABLE). Por eso se fija search_path y se revoca el acceso a PUBLIC. No hay GRANT: Flyway y la
-- aplicacion usan el mismo rol (spring.datasource, sin credenciales separadas para Flyway), que es el dueño de la
-- funcion y puede ejecutarla. Si algun dia se separan los roles, el rol de la app necesita un GRANT EXECUTE
-- explicito en una migracion nueva. Solo la llama EliminacionAlumnoService, con el alumnoId del JWT.
--
-- No toca el catalogo global: ejercicio, grupo_muscular, fuente_alimento, ni los alimentos y porciones globales
-- (creador_id nulo). Solo borra los alimentos MANUAL que cargo el propio usuario del alumno.
CREATE FUNCTION eliminar_datos_alumno(p_alumno_id UUID) RETURNS void
    LANGUAGE plpgsql
    SECURITY DEFINER
    SET search_path = public, pg_temp
AS $$
DECLARE
    v_usuario_id UUID;
BEGIN
    SELECT usuario_id INTO v_usuario_id FROM alumno WHERE id = p_alumno_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'El alumno no existe' USING ERRCODE = 'no_data_found';
    END IF;

    ALTER TABLE dia_rutina DISABLE TRIGGER tg_dia_rutina_inmutable;
    ALTER TABLE ejercicio_rutina DISABLE TRIGGER tg_ejercicio_rutina_inmutable;
    ALTER TABLE version_rutina DISABLE TRIGGER tg_version_rutina_solo_cerrar;
    ALTER TABLE dia_plan DISABLE TRIGGER tg_dia_plan_inmutable;
    ALTER TABLE comida_planificada DISABLE TRIGGER tg_comida_planificada_inmutable;
    ALTER TABLE alimento_planificado_comida DISABLE TRIGGER tg_alimento_planificado_comida_inmutable;
    ALTER TABLE version_plan DISABLE TRIGGER tg_version_plan_solo_cerrar;
    ALTER TABLE registro_comida DISABLE TRIGGER tg_registro_comida_inmutable;
    ALTER TABLE alimento_consumido DISABLE TRIGGER tg_alimento_consumido_inmutable;
    ALTER TABLE registro_libre_comida DISABLE TRIGGER tg_registro_libre_comida_inmutable;
    ALTER TABLE evento_actividad DISABLE TRIGGER tg_evento_actividad_inmutable;
    ALTER TABLE resumen_semanal DISABLE TRIGGER tg_resumen_semanal_inmutable;

    -- Lo que registro el alumno, hijos primero.
    DELETE FROM serie_realizada WHERE entrenamiento_id IN (
        SELECT id FROM entrenamiento_realizado WHERE alumno_id = p_alumno_id);
    DELETE FROM entrenamiento_realizado WHERE alumno_id = p_alumno_id;
    DELETE FROM alimento_consumido WHERE registro_comida_id IN (
        SELECT id FROM registro_comida WHERE alumno_id = p_alumno_id);
    DELETE FROM registro_libre_comida WHERE registro_comida_id IN (
        SELECT id FROM registro_comida WHERE alumno_id = p_alumno_id);
    DELETE FROM registro_comida WHERE alumno_id = p_alumno_id;
    DELETE FROM evento_actividad WHERE alumno_id = p_alumno_id;
    DELETE FROM alerta_inactividad WHERE alumno_id = p_alumno_id;
    DELETE FROM resumen_semanal WHERE alumno_id = p_alumno_id;
    DELETE FROM registro_peso WHERE alumno_id = p_alumno_id;
    DELETE FROM foto_progreso WHERE alumno_id = p_alumno_id;

    -- El plan de alimentacion que se le armo (las comidas ya no estan referenciadas por registros).
    DELETE FROM alimento_planificado_comida WHERE comida_planificada_id IN (
        SELECT c.id FROM comida_planificada c
        JOIN dia_plan d ON d.id = c.dia_plan_id
        JOIN version_plan v ON v.id = d.version_plan_id
        JOIN plan_alimentacion p ON p.id = v.plan_id
        WHERE p.alumno_id = p_alumno_id);
    DELETE FROM comida_planificada WHERE dia_plan_id IN (
        SELECT d.id FROM dia_plan d
        JOIN version_plan v ON v.id = d.version_plan_id
        JOIN plan_alimentacion p ON p.id = v.plan_id
        WHERE p.alumno_id = p_alumno_id);
    DELETE FROM dia_plan WHERE version_plan_id IN (
        SELECT v.id FROM version_plan v
        JOIN plan_alimentacion p ON p.id = v.plan_id
        WHERE p.alumno_id = p_alumno_id);
    DELETE FROM version_plan WHERE plan_id IN (
        SELECT id FROM plan_alimentacion WHERE alumno_id = p_alumno_id);
    DELETE FROM plan_alimentacion WHERE alumno_id = p_alumno_id;

    -- La rutina (los entrenamientos y sus series ya se borraron arriba).
    DELETE FROM ejercicio_rutina WHERE dia_rutina_id IN (
        SELECT d.id FROM dia_rutina d
        JOIN version_rutina v ON v.id = d.version_rutina_id
        JOIN rutina r ON r.id = v.rutina_id
        WHERE r.alumno_id = p_alumno_id);
    DELETE FROM dia_rutina WHERE version_rutina_id IN (
        SELECT v.id FROM version_rutina v
        JOIN rutina r ON r.id = v.rutina_id
        WHERE r.alumno_id = p_alumno_id);
    DELETE FROM version_rutina WHERE rutina_id IN (
        SELECT id FROM rutina WHERE alumno_id = p_alumno_id);
    DELETE FROM rutina WHERE alumno_id = p_alumno_id;

    DELETE FROM restriccion_alumno WHERE alumno_id = p_alumno_id;

    -- Alimentos cargados a mano por el usuario del alumno, ya sin referencias de su plan ni de sus registros.
    DELETE FROM porcion_alimento WHERE alimento_id IN (
        SELECT id FROM alimento WHERE creador_id = v_usuario_id);
    DELETE FROM alimento WHERE creador_id = v_usuario_id;

    DELETE FROM refresh_token WHERE usuario_id = v_usuario_id;
    DELETE FROM alumno WHERE id = p_alumno_id;
    DELETE FROM usuario WHERE id = v_usuario_id;

    ALTER TABLE dia_rutina ENABLE TRIGGER tg_dia_rutina_inmutable;
    ALTER TABLE ejercicio_rutina ENABLE TRIGGER tg_ejercicio_rutina_inmutable;
    ALTER TABLE version_rutina ENABLE TRIGGER tg_version_rutina_solo_cerrar;
    ALTER TABLE dia_plan ENABLE TRIGGER tg_dia_plan_inmutable;
    ALTER TABLE comida_planificada ENABLE TRIGGER tg_comida_planificada_inmutable;
    ALTER TABLE alimento_planificado_comida ENABLE TRIGGER tg_alimento_planificado_comida_inmutable;
    ALTER TABLE version_plan ENABLE TRIGGER tg_version_plan_solo_cerrar;
    ALTER TABLE registro_comida ENABLE TRIGGER tg_registro_comida_inmutable;
    ALTER TABLE alimento_consumido ENABLE TRIGGER tg_alimento_consumido_inmutable;
    ALTER TABLE registro_libre_comida ENABLE TRIGGER tg_registro_libre_comida_inmutable;
    ALTER TABLE evento_actividad ENABLE TRIGGER tg_evento_actividad_inmutable;
    ALTER TABLE resumen_semanal ENABLE TRIGGER tg_resumen_semanal_inmutable;
END;
$$;

REVOKE ALL ON FUNCTION eliminar_datos_alumno(UUID) FROM PUBLIC;
