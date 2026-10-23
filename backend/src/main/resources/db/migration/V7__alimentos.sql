-- Parte 11a (base de alimentos): alimentos con su porcion. Los macros viven SOLO en la porcion; el resto
-- se calcula como cantidad x macros de la porcion. No hay datos de semilla: la curaduria (Excel) se carga
-- en otra migracion y Open Food Facts se agrega a demanda al escanear un codigo de barras.

CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE TABLE fuente_alimento (
    codigo VARCHAR(20) PRIMARY KEY
);

-- Valores fijos del dominio (no son alimentos).
INSERT INTO fuente_alimento (codigo) VALUES ('CURADURIA'), ('OPEN_FOOD_FACTS'), ('MANUAL');

CREATE TABLE alimento (
    id              UUID         PRIMARY KEY,
    nombre          VARCHAR(150) NOT NULL,
    marca           VARCHAR(100),
    codigo_barras   VARCHAR(14),
    fuente          VARCHAR(20)  NOT NULL,
    -- usuario que lo cargo a mano; null en CURADURIA y OPEN_FOOD_FACTS (son globales)
    creador_id      UUID,
    creado_en       TIMESTAMPTZ  NOT NULL,
    -- La mantiene la base: nombre y marca normalizados (sin mayusculas ni acentos) contra los que se busca.
    nombre_busqueda TEXT         GENERATED ALWAYS AS (normalizar_busqueda(nombre || ' ' || coalesce(marca, ''))) STORED,
    CONSTRAINT fk_alimento_fuente FOREIGN KEY (fuente) REFERENCES fuente_alimento (codigo),
    CONSTRAINT fk_alimento_creador FOREIGN KEY (creador_id) REFERENCES usuario (id),
    -- Un MANUAL siempre tiene dueño y los globales nunca.
    CONSTRAINT ck_alimento_creador CHECK ((fuente = 'MANUAL') = (creador_id IS NOT NULL)),
    CONSTRAINT ck_alimento_codigo_barras CHECK (codigo_barras IS NULL OR codigo_barras ~ '^[0-9]{8,14}$')
);

-- Un codigo de barras identifica un solo alimento global; los MANUAL son privados, asi que solo
-- tienen que ser unicos por creador (otro usuario no puede enterarse de que existen).
CREATE UNIQUE INDEX uq_alimento_codigo_global ON alimento (codigo_barras)
    WHERE codigo_barras IS NOT NULL AND fuente <> 'MANUAL';
CREATE UNIQUE INDEX uq_alimento_codigo_manual ON alimento (creador_id, codigo_barras)
    WHERE codigo_barras IS NOT NULL AND fuente = 'MANUAL';

-- Busqueda por texto parcial (LIKE '%texto%') sobre el nombre normalizado.
CREATE INDEX idx_alimento_busqueda ON alimento USING gin (nombre_busqueda gin_trgm_ops);
CREATE INDEX idx_alimento_creador ON alimento (creador_id) WHERE creador_id IS NOT NULL;

CREATE TABLE porcion_alimento (
    id            UUID          PRIMARY KEY,
    alimento_id   UUID          NOT NULL,
    descripcion   VARCHAR(100)  NOT NULL,
    gramos        NUMERIC(7,2)  NOT NULL,
    kcal          NUMERIC(7,2)  NOT NULL,
    proteinas     NUMERIC(7,2)  NOT NULL,
    carbohidratos NUMERIC(7,2)  NOT NULL,
    grasas        NUMERIC(7,2)  NOT NULL,
    -- la porcion en la que se expresa el alimento por defecto; exactamente una por alimento
    es_base       BOOLEAN       NOT NULL,
    CONSTRAINT fk_porcion_alimento FOREIGN KEY (alimento_id) REFERENCES alimento (id),
    CONSTRAINT ck_porcion_gramos CHECK (gramos > 0 AND gramos <= 10000),
    CONSTRAINT ck_porcion_kcal CHECK (kcal BETWEEN 0 AND 10000),
    CONSTRAINT ck_porcion_proteinas CHECK (proteinas BETWEEN 0 AND 10000),
    CONSTRAINT ck_porcion_carbohidratos CHECK (carbohidratos BETWEEN 0 AND 10000),
    CONSTRAINT ck_porcion_grasas CHECK (grasas BETWEEN 0 AND 10000)
);

CREATE INDEX idx_porcion_alimento ON porcion_alimento (alimento_id);
CREATE UNIQUE INDEX uq_porcion_base ON porcion_alimento (alimento_id) WHERE es_base;
