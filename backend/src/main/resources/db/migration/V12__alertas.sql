-- Parte 15a-2 (engagement): alertas de inactividad para el coach (RF-04, sin la notificacion push).
-- Se generan al leer el tablero con INSERT ... ON CONFLICT DO NOTHING: la UNIQUE las hace idempotentes y seguras
-- con lecturas concurrentes. Una alerta VISTA sigue ocupando su (alumno, tipo, semana), asi que no se regenera esa
-- semana; la semana siguiente es otra clave y puede aparecer una nueva.

CREATE TABLE alerta_inactividad (
    id             UUID         PRIMARY KEY,
    alumno_id      UUID         NOT NULL,
    tipo           VARCHAR(20)  NOT NULL,
    -- lunes de la semana en la zona horaria del alumno (RACHA_PERDIDA: la semana de su ultima actividad, D-128)
    semana_inicio  DATE         NOT NULL,
    estado         VARCHAR(10)  NOT NULL,
    creada_en      TIMESTAMPTZ  NOT NULL,
    vista_en       TIMESTAMPTZ,
    -- lo usara la futura parte de push para no avisar dos veces; hoy nadie lo escribe
    notificada_en  TIMESTAMPTZ,
    -- dato del tipo: dias sin actividad (INACTIVIDAD) o dias de la racha perdida (RACHA_PERDIDA); null en SIN_ENTRENAR
    valor          INTEGER,
    CONSTRAINT fk_alerta_inactividad_alumno FOREIGN KEY (alumno_id) REFERENCES alumno (id),
    CONSTRAINT uq_alerta_inactividad_semana UNIQUE (alumno_id, tipo, semana_inicio),
    CONSTRAINT ck_alerta_inactividad_tipo CHECK (tipo IN ('INACTIVIDAD', 'SIN_ENTRENAR', 'RACHA_PERDIDA')),
    CONSTRAINT ck_alerta_inactividad_estado CHECK (estado IN ('ABIERTA', 'VISTA')),
    CONSTRAINT ck_alerta_inactividad_vista CHECK ((estado = 'VISTA') = (vista_en IS NOT NULL)),
    CONSTRAINT ck_alerta_inactividad_valor CHECK (valor IS NULL OR valor >= 0)
);

-- Alertas de un alumno (listado del coach) y alertas abiertas de varios alumnos (tablero).
CREATE INDEX idx_alerta_inactividad_alumno_semana ON alerta_inactividad (alumno_id, semana_inicio DESC);
