-- Parte 9 (entrenamientos): la sesion que el alumno ejecuta y las series que registra, aun sin conexion.
-- Los ids los genera el cliente (UUID): son la clave de idempotencia de la sincronizacion. Lo ejecutado
-- apunta a la version de la rutina con la que se hizo (regla 4). Ninguna FK borra en cascada.

-- Garantiza que el dia pertenece a la version: base del FK compuesto de entrenamiento_realizado.
-- Es un indice mas sobre una tabla historica; no toca ninguna fila.
ALTER TABLE dia_rutina ADD CONSTRAINT uq_dia_rutina_id_version UNIQUE (id, version_rutina_id);

CREATE TABLE entrenamiento_realizado (
    id                 UUID         PRIMARY KEY,
    alumno_id          UUID         NOT NULL,
    version_rutina_id  UUID         NOT NULL,
    dia_rutina_id      UUID         NOT NULL,
    estado             VARCHAR(10)  NOT NULL,
    iniciado_en        TIMESTAMPTZ  NOT NULL,
    -- null mientras la sesion esta EN_CURSO
    finalizado_en      TIMESTAMPTZ,
    -- reloj del servidor: cuando llego la sesion, distinto de cuando se hizo (iniciado_en)
    creado_en          TIMESTAMPTZ  NOT NULL,
    CONSTRAINT fk_entrenamiento_alumno FOREIGN KEY (alumno_id) REFERENCES alumno (id),
    -- La version se deriva del dia: el FK compuesto impide que apunten a versiones distintas.
    CONSTRAINT fk_entrenamiento_dia_version FOREIGN KEY (dia_rutina_id, version_rutina_id)
        REFERENCES dia_rutina (id, version_rutina_id),
    CONSTRAINT ck_entrenamiento_estado CHECK (estado IN ('EN_CURSO', 'FINALIZADO')),
    CONSTRAINT ck_entrenamiento_finalizado CHECK ((estado = 'EN_CURSO') = (finalizado_en IS NULL)),
    CONSTRAINT ck_entrenamiento_fechas CHECK (finalizado_en IS NULL OR finalizado_en >= iniciado_en)
);

-- Historial del alumno: sus ultimas sesiones, la mas reciente primero.
CREATE INDEX idx_entrenamiento_alumno_inicio ON entrenamiento_realizado (alumno_id, iniciado_en DESC);

CREATE TABLE serie_realizada (
    id                   UUID          PRIMARY KEY,
    entrenamiento_id     UUID          NOT NULL,
    -- lo que realmente se hizo (catalogo)
    ejercicio_id         UUID          NOT NULL,
    -- el ejercicio planificado al que corresponde o reemplaza; null si es un ejercicio extra (D-37)
    ejercicio_rutina_id  UUID,
    -- posicion dentro de la sesion; la manda el cliente
    orden                INTEGER       NOT NULL,
    peso_kg              NUMERIC(6,2)  NOT NULL,
    repeticiones         INTEGER       NOT NULL,
    -- null (no se registro) no es lo mismo que 0 (ninguna repeticion en reserva)
    rir                  INTEGER,
    realizada_en         TIMESTAMPTZ   NOT NULL,
    creado_en            TIMESTAMPTZ   NOT NULL,
    CONSTRAINT fk_serie_entrenamiento FOREIGN KEY (entrenamiento_id) REFERENCES entrenamiento_realizado (id),
    CONSTRAINT fk_serie_ejercicio FOREIGN KEY (ejercicio_id) REFERENCES ejercicio (id),
    CONSTRAINT fk_serie_ejercicio_rutina FOREIGN KEY (ejercicio_rutina_id) REFERENCES ejercicio_rutina (id),
    CONSTRAINT uq_serie_orden UNIQUE (entrenamiento_id, orden),
    CONSTRAINT ck_serie_orden CHECK (orden BETWEEN 1 AND 200),
    -- 0 es valido: ejercicios con el peso corporal
    CONSTRAINT ck_serie_peso CHECK (peso_kg BETWEEN 0 AND 999.99),
    CONSTRAINT ck_serie_repeticiones CHECK (repeticiones BETWEEN 1 AND 100),
    CONSTRAINT ck_serie_rir CHECK (rir IS NULL OR rir BETWEEN 0 AND 5)
);
