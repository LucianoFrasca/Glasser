-- Parte 13a (progreso): peso corporal y fotos de progreso del alumno, aun sin conexion.
-- Los ids los genera el cliente (UUID): son la clave de idempotencia de la sincronizacion. Ninguna FK
-- borra en cascada. Son datos de salud (RNF-29): el alumno puede borrarlos, por eso las filas NO son inmutables.

CREATE TABLE registro_peso (
    id             UUID          PRIMARY KEY,
    alumno_id      UUID          NOT NULL,
    -- dia al que corresponde el peso, segun el dispositivo
    fecha          DATE          NOT NULL,
    -- kg con a lo sumo 1 decimal; el servicio rechaza mas decimales y el CHECK acota el rango
    kg             NUMERIC(4,1)  NOT NULL,
    -- reloj del servidor
    creado_en      TIMESTAMPTZ   NOT NULL,
    actualizado_en TIMESTAMPTZ   NOT NULL,
    CONSTRAINT fk_registro_peso_alumno FOREIGN KEY (alumno_id) REFERENCES alumno (id),
    -- un peso por alumno y dia: guardar de nuevo el mismo dia reemplaza el valor
    CONSTRAINT uq_registro_peso_alumno_fecha UNIQUE (alumno_id, fecha),
    CONSTRAINT ck_registro_peso_kg CHECK (kg BETWEEN 20 AND 500),
    CONSTRAINT ck_registro_peso_fecha CHECK (fecha >= DATE '2020-01-01'),
    CONSTRAINT ck_registro_peso_actualizado CHECK (actualizado_en >= creado_en)
);

CREATE TABLE foto_progreso (
    id         UUID         PRIMARY KEY,
    alumno_id  UUID         NOT NULL,
    fecha      DATE         NOT NULL,
    -- nombre del archivo en el almacenamiento: lo genera el servidor, nunca viene del cliente
    archivo    UUID         NOT NULL,
    -- tamano del JPEG ya re-codificado
    bytes      INTEGER      NOT NULL,
    creado_en  TIMESTAMPTZ  NOT NULL,
    CONSTRAINT fk_foto_progreso_alumno FOREIGN KEY (alumno_id) REFERENCES alumno (id),
    CONSTRAINT uq_foto_progreso_archivo UNIQUE (archivo),
    CONSTRAINT ck_foto_progreso_bytes CHECK (bytes BETWEEN 1 AND 5242880),
    CONSTRAINT ck_foto_progreso_fecha CHECK (fecha >= DATE '2020-01-01')
);

-- Listado del alumno: sus fotos, la mas reciente primero.
CREATE INDEX idx_foto_progreso_alumno_fecha ON foto_progreso (alumno_id, fecha DESC, creado_en DESC);
