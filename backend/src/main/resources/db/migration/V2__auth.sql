-- Parte 4 (auth): usuarios, coaches y refresh tokens.
-- email es CITEXT: "Ana@x.com" y "ana@x.com" son la misma cuenta y el UNIQUE lo garantiza.
CREATE TABLE usuario (
    id            UUID         PRIMARY KEY,
    email         CITEXT       NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    rol           VARCHAR(10)  NOT NULL CHECK (rol IN ('COACH', 'ALUMNO')),
    nombre        VARCHAR(100) NOT NULL,
    creado_en     TIMESTAMPTZ  NOT NULL
);

-- Un coach es un usuario con rol COACH (1:1). Su id es el coachId que viaja en el JWT.
CREATE TABLE coach (
    id         UUID PRIMARY KEY,
    usuario_id UUID NOT NULL UNIQUE REFERENCES usuario (id)
);

-- Solo se guarda el SHA-256 (hex) del refresh token; el valor en claro nunca se persiste.
CREATE TABLE refresh_token (
    id          UUID        PRIMARY KEY,
    usuario_id  UUID        NOT NULL REFERENCES usuario (id),
    hash        VARCHAR(64) NOT NULL UNIQUE,
    expira_en   TIMESTAMPTZ NOT NULL,
    revocado_en TIMESTAMPTZ,
    creado_en   TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_refresh_token_usuario ON refresh_token (usuario_id);
