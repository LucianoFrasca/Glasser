-- Parte 15a-1 (engagement): zona horaria del alumno y eventos de actividad, de los que se deriva la racha.
-- Sin backfill: los eventos arrancan vacios y se acumulan desde esta version.

-- Zona IANA con la que se corta el dia y la semana del alumno. El servicio la valida contra la lista de la JVM.
ALTER TABLE alumno ADD COLUMN zona_horaria VARCHAR(64) NOT NULL DEFAULT 'America/Argentina/Buenos_Aires';
ALTER TABLE alumno ADD CONSTRAINT ck_alumno_zona_horaria CHECK (char_length(btrim(zona_horaria)) > 0);

-- Solo de alta (como el historico de V5 y V8): un evento ocurrio y no se corrige ni se borra.
CREATE TABLE evento_actividad (
    id             UUID         PRIMARY KEY,
    alumno_id      UUID         NOT NULL,
    tipo           VARCHAR(30)  NOT NULL,
    -- id del registro de origen (entrenamiento, registro de comida o peso)
    referencia_id  UUID         NOT NULL,
    ocurrido_en    TIMESTAMPTZ  NOT NULL,
    -- dia local del alumno, calculado al ocurrir con la zona que tenia en ese momento: cambiar de zona despues no lo mueve
    fecha_local    DATE         NOT NULL,
    CONSTRAINT fk_evento_actividad_alumno FOREIGN KEY (alumno_id) REFERENCES alumno (id),
    CONSTRAINT ck_evento_actividad_tipo CHECK (tipo IN ('ENTRENAMIENTO_FINALIZADO', 'COMIDA_REGISTRADA', 'PESO_REGISTRADO')),
    -- idempotencia: un registro de origen genera a lo sumo un evento de su tipo
    CONSTRAINT uq_evento_actividad_origen UNIQUE (tipo, referencia_id)
);

-- La racha lee las fechas locales con actividad de un alumno.
CREATE INDEX idx_evento_actividad_alumno_fecha ON evento_actividad (alumno_id, fecha_local);

CREATE TRIGGER tg_evento_actividad_inmutable BEFORE UPDATE OR DELETE ON evento_actividad
    FOR EACH ROW EXECUTE FUNCTION rechazar_cambio_de_historico();
