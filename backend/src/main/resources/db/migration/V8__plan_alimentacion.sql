-- Parte 11b (plan de alimentacion versionado): contenedor 1:1 por alumno y, debajo, versiones inmutables.
-- Cada version tiene los dias de la semana que el coach arma (cada dia con sus comidas) y los totales de
-- cada dia precalculados. Guardar el plan cierra la version vigente (fecha_fin) y crea una nueva completa.
-- Ninguna FK borra en cascada: el historico no se pierde por accidente.

-- Permite que el FK compuesto de alimento_planificado_comida garantice que la porcion es del alimento.
-- Es una restriccion sobre columnas que ya son unicas (id es la clave): no toca ninguna fila.
ALTER TABLE porcion_alimento ADD CONSTRAINT uq_porcion_id_alimento UNIQUE (id, alimento_id);

CREATE TABLE plan_alimentacion (
    id         UUID        PRIMARY KEY,
    alumno_id  UUID        NOT NULL,
    creado_en  TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_plan_alimentacion_alumno UNIQUE (alumno_id),
    CONSTRAINT fk_plan_alimentacion_alumno FOREIGN KEY (alumno_id) REFERENCES alumno (id)
);

CREATE TABLE version_plan (
    id            UUID        PRIMARY KEY,
    plan_id       UUID        NOT NULL,
    numero        INTEGER     NOT NULL,
    fecha_inicio  TIMESTAMPTZ NOT NULL,
    -- null mientras la version esta vigente
    fecha_fin     TIMESTAMPTZ,
    CONSTRAINT fk_version_plan_plan FOREIGN KEY (plan_id) REFERENCES plan_alimentacion (id),
    CONSTRAINT uq_version_plan_numero UNIQUE (plan_id, numero),
    CONSTRAINT ck_version_plan_numero CHECK (numero >= 1),
    CONSTRAINT ck_version_plan_fechas CHECK (fecha_fin IS NULL OR fecha_fin >= fecha_inicio)
);

-- Una sola version vigente por plan, aun con dos guardados concurrentes.
CREATE UNIQUE INDEX uq_version_plan_vigente ON version_plan (plan_id) WHERE fecha_fin IS NULL;

CREATE TABLE dia_plan (
    id               UUID          PRIMARY KEY,
    version_plan_id  UUID          NOT NULL,
    dia_semana       VARCHAR(10)   NOT NULL,
    -- Totales del dia (suma de cantidad x macros de la porcion de cada alimento), calculados al guardar.
    -- Un dia sin comidas (descanso) tiene todos en 0. NUMERIC(14,2) cubre el peor caso posible de los limites.
    kcal             NUMERIC(14,2) NOT NULL,
    proteinas        NUMERIC(14,2) NOT NULL,
    carbohidratos    NUMERIC(14,2) NOT NULL,
    grasas           NUMERIC(14,2) NOT NULL,
    CONSTRAINT fk_dia_plan_version FOREIGN KEY (version_plan_id) REFERENCES version_plan (id),
    CONSTRAINT uq_dia_plan_dia UNIQUE (version_plan_id, dia_semana),
    CONSTRAINT ck_dia_plan_dia CHECK (dia_semana IN ('LUNES', 'MARTES', 'MIERCOLES', 'JUEVES', 'VIERNES', 'SABADO', 'DOMINGO')),
    CONSTRAINT ck_dia_plan_kcal CHECK (kcal >= 0),
    CONSTRAINT ck_dia_plan_proteinas CHECK (proteinas >= 0),
    CONSTRAINT ck_dia_plan_carbohidratos CHECK (carbohidratos >= 0),
    CONSTRAINT ck_dia_plan_grasas CHECK (grasas >= 0)
);

CREATE TABLE comida_planificada (
    id           UUID        PRIMARY KEY,
    dia_plan_id  UUID        NOT NULL,
    nombre       VARCHAR(60) NOT NULL,
    orden        INTEGER     NOT NULL,
    CONSTRAINT fk_comida_planificada_dia FOREIGN KEY (dia_plan_id) REFERENCES dia_plan (id),
    CONSTRAINT uq_comida_planificada_orden UNIQUE (dia_plan_id, orden),
    CONSTRAINT ck_comida_planificada_nombre CHECK (char_length(btrim(nombre)) > 0),
    CONSTRAINT ck_comida_planificada_orden CHECK (orden >= 0)
);

CREATE INDEX idx_comida_planificada_dia ON comida_planificada (dia_plan_id);

-- El nombre es unico dentro del dia, sin distinguir mayusculas ni espacios sobrantes.
CREATE UNIQUE INDEX uq_comida_planificada_nombre ON comida_planificada (dia_plan_id, lower(btrim(nombre)));

CREATE TABLE alimento_planificado_comida (
    id                     UUID         PRIMARY KEY,
    comida_planificada_id  UUID         NOT NULL,
    alimento_id            UUID         NOT NULL,
    porcion_id             UUID         NOT NULL,
    -- cantidad de porciones; los macros del alimento son cantidad x macros de la porcion
    cantidad               NUMERIC(6,2) NOT NULL,
    orden                  INTEGER      NOT NULL,
    CONSTRAINT fk_alimento_planificado_comida FOREIGN KEY (comida_planificada_id) REFERENCES comida_planificada (id),
    -- Compuesto: la porcion tiene que ser del alimento indicado (y el alimento existe).
    CONSTRAINT fk_alimento_planificado_porcion FOREIGN KEY (porcion_id, alimento_id)
        REFERENCES porcion_alimento (id, alimento_id),
    CONSTRAINT uq_alimento_planificado_orden UNIQUE (comida_planificada_id, orden),
    CONSTRAINT uq_alimento_planificado_alimento UNIQUE (comida_planificada_id, alimento_id),
    CONSTRAINT ck_alimento_planificado_cantidad CHECK (cantidad > 0),
    CONSTRAINT ck_alimento_planificado_orden CHECK (orden >= 0)
);

CREATE INDEX idx_alimento_planificado_comida ON alimento_planificado_comida (comida_planificada_id);
CREATE INDEX idx_alimento_planificado_porcion ON alimento_planificado_comida (porcion_id, alimento_id);

-- Defensa en profundidad de la regla 4 (igual que V5): los dias, comidas y alimentos de una version nunca se
-- modifican ni se borran; de una version solo se admite cerrarla una vez (fecha_fin de null a una fecha).
-- Reusa rechazar_cambio_de_historico() de V5. TRUNCATE no dispara estos triggers de fila.
CREATE TRIGGER tg_dia_plan_inmutable BEFORE UPDATE OR DELETE ON dia_plan
    FOR EACH ROW EXECUTE FUNCTION rechazar_cambio_de_historico();

CREATE TRIGGER tg_comida_planificada_inmutable BEFORE UPDATE OR DELETE ON comida_planificada
    FOR EACH ROW EXECUTE FUNCTION rechazar_cambio_de_historico();

CREATE TRIGGER tg_alimento_planificado_comida_inmutable BEFORE UPDATE OR DELETE ON alimento_planificado_comida
    FOR EACH ROW EXECUTE FUNCTION rechazar_cambio_de_historico();

CREATE FUNCTION solo_cerrar_version_plan() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'UPDATE'
        AND OLD.fecha_fin IS NULL AND NEW.fecha_fin IS NOT NULL
        AND (NEW.id, NEW.plan_id, NEW.numero, NEW.fecha_inicio)
            IS NOT DISTINCT FROM (OLD.id, OLD.plan_id, OLD.numero, OLD.fecha_inicio) THEN
        RETURN NEW;
    END IF;
    RAISE EXCEPTION 'Una version del plan de alimentacion solo se puede cerrar una vez: no se modifica ni se borra'
        USING ERRCODE = 'restrict_violation';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER tg_version_plan_solo_cerrar BEFORE UPDATE OR DELETE ON version_plan
    FOR EACH ROW EXECUTE FUNCTION solo_cerrar_version_plan();

-- Los macros por alimento planificado se calculan al leer desde la porcion (D-73): si una porcion que un
-- plan ya uso cambiara, una version cerrada dejaria de sumar su total guardado. Editar un alimento
-- implica crear una porcion nueva.
CREATE FUNCTION porcion_alimento_inmutable() RETURNS trigger AS $$
BEGIN
    IF (NEW.gramos, NEW.kcal, NEW.proteinas, NEW.carbohidratos, NEW.grasas)
        IS DISTINCT FROM (OLD.gramos, OLD.kcal, OLD.proteinas, OLD.carbohidratos, OLD.grasas) THEN
        RAISE EXCEPTION 'Los macros de una porcion no se modifican: se crea una porcion nueva'
            USING ERRCODE = 'restrict_violation';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER tg_porcion_alimento_inmutable BEFORE UPDATE ON porcion_alimento
    FOR EACH ROW EXECUTE FUNCTION porcion_alimento_inmutable();
