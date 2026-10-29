-- Parte 12 (registro de comidas del alumno): lo que el alumno comio contra lo que el plan le asignaba (RF-03).
-- Los ids de registro_comida los genera el cliente (UUID): son la clave de idempotencia de la sincronizacion.
-- Los macros no se guardan: se calculan como cantidad x macros de la porcion (regla 5). En una comida LIBRE
-- no hay macros (null, no 0). PLAN_COMPLETO tampoco guarda alimentos: lo consumido es lo planificado, y una
-- comida planificada es inmutable (V8). Ninguna FK borra en cascada.

CREATE TABLE registro_comida (
    id                     UUID        PRIMARY KEY,
    alumno_id              UUID        NOT NULL,
    comida_planificada_id  UUID        NOT NULL,
    -- dia calendario que el alumno comio (fecha local del dispositivo)
    fecha                  DATE        NOT NULL,
    modalidad              VARCHAR(20) NOT NULL,
    -- reloj del servidor: cuando llego el registro, distinto de cuando se comio (fecha)
    creado_en              TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_registro_comida_alumno FOREIGN KEY (alumno_id) REFERENCES alumno (id),
    CONSTRAINT fk_registro_comida_comida FOREIGN KEY (comida_planificada_id) REFERENCES comida_planificada (id),
    -- Una comida planificada se registra una sola vez por dia y por alumno.
    CONSTRAINT uq_registro_comida_dia UNIQUE (alumno_id, comida_planificada_id, fecha),
    CONSTRAINT ck_registro_comida_modalidad CHECK (modalidad IN ('PLAN_COMPLETO', 'EDITADO', 'REEMPLAZADO', 'LIBRE')),
    CONSTRAINT ck_registro_comida_fecha CHECK (fecha >= DATE '2020-01-01')
);

-- Consulta del dia del alumno.
CREATE INDEX idx_registro_comida_alumno_fecha ON registro_comida (alumno_id, fecha);
CREATE INDEX idx_registro_comida_comida ON registro_comida (comida_planificada_id);

-- Alimentos que el alumno comio en un registro EDITADO (cantidades distintas) o REEMPLAZADO (otros alimentos).
CREATE TABLE alimento_consumido (
    id                UUID         PRIMARY KEY,
    registro_comida_id UUID        NOT NULL,
    alimento_id       UUID         NOT NULL,
    porcion_id        UUID         NOT NULL,
    -- cantidad de porciones; los macros son cantidad x macros de la porcion
    cantidad          NUMERIC(6,2) NOT NULL,
    orden             INTEGER      NOT NULL,
    CONSTRAINT fk_alimento_consumido_registro FOREIGN KEY (registro_comida_id) REFERENCES registro_comida (id),
    -- Compuesto: la porcion tiene que ser del alimento indicado (y el alimento existe).
    CONSTRAINT fk_alimento_consumido_porcion FOREIGN KEY (porcion_id, alimento_id)
        REFERENCES porcion_alimento (id, alimento_id),
    CONSTRAINT uq_alimento_consumido_alimento UNIQUE (registro_comida_id, alimento_id),
    CONSTRAINT uq_alimento_consumido_orden UNIQUE (registro_comida_id, orden),
    CONSTRAINT ck_alimento_consumido_cantidad CHECK (cantidad > 0),
    CONSTRAINT ck_alimento_consumido_orden CHECK (orden >= 0)
);

CREATE INDEX idx_alimento_consumido_porcion ON alimento_consumido (porcion_id, alimento_id);

-- Texto de un registro LIBRE (comio algo que no esta en el plan ni se detalla): cuenta como registrada, sin macros.
CREATE TABLE registro_libre_comida (
    id                 UUID         PRIMARY KEY,
    registro_comida_id UUID         NOT NULL,
    descripcion        VARCHAR(300) NOT NULL,
    CONSTRAINT fk_registro_libre_registro FOREIGN KEY (registro_comida_id) REFERENCES registro_comida (id),
    CONSTRAINT uq_registro_libre_registro UNIQUE (registro_comida_id),
    CONSTRAINT ck_registro_libre_descripcion CHECK (char_length(btrim(descripcion)) > 0)
);

-- Defensa en profundidad (igual que V5 y V8): un registro de comida es historico, nunca se modifica ni se borra.
-- Reusa rechazar_cambio_de_historico() de V5. El INSERT ... ON CONFLICT DO NOTHING y el TRUNCATE no los disparan.
CREATE TRIGGER tg_registro_comida_inmutable BEFORE UPDATE OR DELETE ON registro_comida
    FOR EACH ROW EXECUTE FUNCTION rechazar_cambio_de_historico();

CREATE TRIGGER tg_alimento_consumido_inmutable BEFORE UPDATE OR DELETE ON alimento_consumido
    FOR EACH ROW EXECUTE FUNCTION rechazar_cambio_de_historico();

CREATE TRIGGER tg_registro_libre_comida_inmutable BEFORE UPDATE OR DELETE ON registro_libre_comida
    FOR EACH ROW EXECUTE FUNCTION rechazar_cambio_de_historico();

-- Un registro tiene alimentos consumidos o un texto libre, nunca los dos. Como las filas no se modifican,
-- alcanza con revisar la otra tabla al insertar.
CREATE FUNCTION registro_comida_contenido_exclusivo() RETURNS trigger AS $$
BEGIN
    IF TG_TABLE_NAME = 'alimento_consumido' THEN
        IF EXISTS (SELECT 1 FROM registro_libre_comida WHERE registro_comida_id = NEW.registro_comida_id) THEN
            RAISE EXCEPTION 'El registro % ya tiene un texto libre: no puede tener alimentos', NEW.registro_comida_id
                USING ERRCODE = 'check_violation';
        END IF;
    ELSIF EXISTS (SELECT 1 FROM alimento_consumido WHERE registro_comida_id = NEW.registro_comida_id) THEN
        RAISE EXCEPTION 'El registro % ya tiene alimentos: no puede tener un texto libre', NEW.registro_comida_id
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER tg_alimento_consumido_exclusivo BEFORE INSERT ON alimento_consumido
    FOR EACH ROW EXECUTE FUNCTION registro_comida_contenido_exclusivo();

CREATE TRIGGER tg_registro_libre_comida_exclusivo BEFORE INSERT ON registro_libre_comida
    FOR EACH ROW EXECUTE FUNCTION registro_comida_contenido_exclusivo();
