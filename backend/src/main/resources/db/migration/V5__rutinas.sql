-- Parte 7b (rutinas versionadas): contenedor 1:1 por alumno y, debajo, versiones inmutables.
-- Guardar una rutina cierra la version vigente (fecha_fin) y crea una nueva completa; una version
-- cerrada nunca se modifica. Ninguna FK borra en cascada: el historico no se pierde por accidente.

CREATE TABLE rutina (
    id         UUID        PRIMARY KEY,
    alumno_id  UUID        NOT NULL,
    creado_en  TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_rutina_alumno UNIQUE (alumno_id),
    CONSTRAINT fk_rutina_alumno FOREIGN KEY (alumno_id) REFERENCES alumno (id)
);

CREATE TABLE version_rutina (
    id            UUID        PRIMARY KEY,
    rutina_id     UUID        NOT NULL,
    numero        INTEGER     NOT NULL,
    fecha_inicio  TIMESTAMPTZ NOT NULL,
    -- null mientras la version esta vigente
    fecha_fin     TIMESTAMPTZ,
    CONSTRAINT fk_version_rutina_rutina FOREIGN KEY (rutina_id) REFERENCES rutina (id),
    CONSTRAINT uq_version_rutina_numero UNIQUE (rutina_id, numero),
    CONSTRAINT ck_version_rutina_numero CHECK (numero >= 1),
    CONSTRAINT ck_version_rutina_fechas CHECK (fecha_fin IS NULL OR fecha_fin >= fecha_inicio)
);

-- Una sola version vigente por rutina, aun con dos guardados concurrentes.
CREATE UNIQUE INDEX uq_version_rutina_vigente ON version_rutina (rutina_id) WHERE fecha_fin IS NULL;

CREATE TABLE dia_rutina (
    id                 UUID        PRIMARY KEY,
    version_rutina_id  UUID        NOT NULL,
    nombre             VARCHAR(60) NOT NULL,
    orden              INTEGER     NOT NULL,
    CONSTRAINT fk_dia_rutina_version FOREIGN KEY (version_rutina_id) REFERENCES version_rutina (id),
    CONSTRAINT uq_dia_rutina_orden UNIQUE (version_rutina_id, orden),
    CONSTRAINT ck_dia_rutina_nombre CHECK (char_length(btrim(nombre)) > 0),
    CONSTRAINT ck_dia_rutina_orden CHECK (orden >= 0)
);

CREATE INDEX idx_dia_rutina_version ON dia_rutina (version_rutina_id);

-- Los nombres de los dias son unicos dentro de la version, sin distinguir mayusculas.
CREATE UNIQUE INDEX uq_dia_rutina_nombre ON dia_rutina (version_rutina_id, lower(nombre));

CREATE TABLE ejercicio_rutina (
    id                  UUID         PRIMARY KEY,
    dia_rutina_id       UUID         NOT NULL,
    ejercicio_id        UUID         NOT NULL,
    orden               INTEGER      NOT NULL,
    series              INTEGER      NOT NULL,
    repeticiones_min    INTEGER      NOT NULL,
    repeticiones_max    INTEGER      NOT NULL,
    descanso_segundos   INTEGER      NOT NULL,
    -- null cuando el coach no sugiere carga (no es lo mismo que 0 kg)
    carga_sugerida_kg   NUMERIC(5,2),
    pide_rir            BOOLEAN      NOT NULL,
    nota                VARCHAR(200),
    CONSTRAINT fk_ejercicio_rutina_dia FOREIGN KEY (dia_rutina_id) REFERENCES dia_rutina (id),
    CONSTRAINT fk_ejercicio_rutina_ejercicio FOREIGN KEY (ejercicio_id) REFERENCES ejercicio (id),
    CONSTRAINT uq_ejercicio_rutina_orden UNIQUE (dia_rutina_id, orden),
    CONSTRAINT ck_ejercicio_rutina_orden CHECK (orden >= 0),
    CONSTRAINT ck_ejercicio_rutina_series CHECK (series BETWEEN 1 AND 10),
    CONSTRAINT ck_ejercicio_rutina_repeticiones_min CHECK (repeticiones_min BETWEEN 1 AND 100),
    CONSTRAINT ck_ejercicio_rutina_repeticiones_max CHECK (repeticiones_max BETWEEN 1 AND 100),
    CONSTRAINT ck_ejercicio_rutina_rango CHECK (repeticiones_min <= repeticiones_max),
    CONSTRAINT ck_ejercicio_rutina_descanso CHECK (descanso_segundos BETWEEN 0 AND 600),
    CONSTRAINT ck_ejercicio_rutina_carga CHECK (carga_sugerida_kg IS NULL OR carga_sugerida_kg >= 0)
);

CREATE INDEX idx_ejercicio_rutina_dia ON ejercicio_rutina (dia_rutina_id);
CREATE INDEX idx_ejercicio_rutina_ejercicio ON ejercicio_rutina (ejercicio_id);

-- Defensa en profundidad de la regla 4: ademas de la aplicacion, la base impide alterar el historico.
-- Los dias y ejercicios de una version nunca se modifican ni se borran; de una version solo se admite
-- cerrarla una vez (fecha_fin de null a una fecha). El error es restrict_violation (clase 23, integridad).
-- TRUNCATE no dispara estos triggers de fila; la eliminacion de datos del alumno (RNF-29) define su
-- propio camino cuando se implemente.
CREATE FUNCTION rechazar_cambio_de_historico() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'Las filas de % son historicas: no se modifican ni se borran', TG_TABLE_NAME
        USING ERRCODE = 'restrict_violation';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER tg_dia_rutina_inmutable BEFORE UPDATE OR DELETE ON dia_rutina
    FOR EACH ROW EXECUTE FUNCTION rechazar_cambio_de_historico();

CREATE TRIGGER tg_ejercicio_rutina_inmutable BEFORE UPDATE OR DELETE ON ejercicio_rutina
    FOR EACH ROW EXECUTE FUNCTION rechazar_cambio_de_historico();

CREATE FUNCTION solo_cerrar_version_rutina() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'UPDATE'
        AND OLD.fecha_fin IS NULL AND NEW.fecha_fin IS NOT NULL
        AND (NEW.id, NEW.rutina_id, NEW.numero, NEW.fecha_inicio)
            IS NOT DISTINCT FROM (OLD.id, OLD.rutina_id, OLD.numero, OLD.fecha_inicio) THEN
        RETURN NEW;
    END IF;
    RAISE EXCEPTION 'Una version de rutina solo se puede cerrar una vez: no se modifica ni se borra'
        USING ERRCODE = 'restrict_violation';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER tg_version_rutina_solo_cerrar BEFORE UPDATE OR DELETE ON version_rutina
    FOR EACH ROW EXECUTE FUNCTION solo_cerrar_version_rutina();
