-- Parte 6 (alumnos): alta e invitación, pausa/baja, restricciones de salud y consentimiento.
CREATE TABLE alumno (
    id                  UUID        PRIMARY KEY,
    usuario_id          UUID        NOT NULL UNIQUE REFERENCES usuario (id),
    coach_id            UUID        NOT NULL REFERENCES coach (id),
    estado              VARCHAR(10) NOT NULL CHECK (estado IN ('INVITADO', 'ACTIVO', 'PAUSADO', 'BAJA')),
    consentimiento_en   TIMESTAMPTZ,
    creado_en           TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_alumno_coach ON alumno (coach_id);

-- Restricciones de salud en tabla separada (RNF-14: datos de salud segregados de los datos de
-- cuenta). A lo sumo una fila vigente por alumno: editar reemplaza el texto, no se historiza.
CREATE TABLE restriccion_alumno (
    id         UUID        PRIMARY KEY,
    alumno_id  UUID        NOT NULL UNIQUE REFERENCES alumno (id),
    texto      TEXT        NOT NULL,
    creado_en  TIMESTAMPTZ NOT NULL
);
