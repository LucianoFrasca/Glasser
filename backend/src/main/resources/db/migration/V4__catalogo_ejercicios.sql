-- Parte 7a (catalogo de ejercicios): grupos musculares y ejercicios. Es un catalogo fijo y de solo
-- lectura: se carga con este seed y la API no lo modifica.

-- Normaliza un texto para buscar sin distinguir mayusculas ni acentos: reemplaza las vocales con
-- tilde, la dieresis y la enie por su letra base y despues pasa a minuscula. Traduce antes de bajar
-- de caja para que las mayusculas acentuadas funcionen aunque la collation del motor no sepa bajar
-- de caja los caracteres no ASCII. Es IMMUTABLE para poder usarla en la columna generada de abajo, y
-- es la misma funcion que se le aplica al texto que escribe el usuario.
CREATE FUNCTION normalizar_busqueda(texto TEXT) RETURNS TEXT
    LANGUAGE sql IMMUTABLE PARALLEL SAFE RETURNS NULL ON NULL INPUT
AS $$
    SELECT lower(translate(texto, 'áéíóúüñÁÉÍÓÚÜÑ', 'aeiouunAEIOUUN'))
$$;

CREATE TABLE grupo_muscular (
    id     UUID        PRIMARY KEY,
    nombre VARCHAR(50) NOT NULL UNIQUE
);

CREATE TABLE ejercicio (
    id                UUID         PRIMARY KEY,
    nombre            VARCHAR(100) NOT NULL UNIQUE,
    grupo_muscular_id UUID         NOT NULL REFERENCES grupo_muscular (id),
    -- La mantiene la base: el nombre normalizado contra el que se busca.
    nombre_busqueda   TEXT         GENERATED ALWAYS AS (normalizar_busqueda(nombre)) STORED
);

CREATE INDEX idx_ejercicio_grupo_muscular ON ejercicio (grupo_muscular_id);

INSERT INTO grupo_muscular (id, nombre)
SELECT gen_random_uuid(), nombre
FROM (VALUES ('Pecho'), ('Espalda'), ('Hombros'), ('Bíceps'), ('Tríceps'), ('Piernas'), ('Glúteos'), ('Core'))
    AS grupos (nombre);

INSERT INTO ejercicio (id, nombre, grupo_muscular_id)
SELECT gen_random_uuid(), e.nombre, g.id
FROM (VALUES
    ('Pecho', 'Press de banca plano con barra'),
    ('Pecho', 'Press inclinado con mancuernas'),
    ('Pecho', 'Aperturas planas con mancuernas'),
    ('Pecho', 'Cruces de cables en polea'),
    ('Pecho', 'Pullover con mancuerna'),
    ('Espalda', 'Dominadas en barra fija'),
    ('Espalda', 'Jalón al pecho en polea'),
    ('Espalda', 'Remo inclinado con barra'),
    ('Espalda', 'Remo a un brazo con mancuerna'),
    ('Espalda', 'Remo sentado en polea baja'),
    ('Hombros', 'Press militar con barra'),
    ('Hombros', 'Vuelos laterales con mancuernas'),
    ('Hombros', 'Vuelos frontales con mancuernas'),
    ('Hombros', 'Vuelos posteriores con mancuernas'),
    ('Hombros', 'Encogimientos de hombros con barra'),
    ('Bíceps', 'Curl de bíceps parado con barra'),
    ('Bíceps', 'Curl alterno con mancuernas'),
    ('Bíceps', 'Curl martillo con mancuernas'),
    ('Bíceps', 'Curl concentrado con mancuerna'),
    ('Bíceps', 'Curl en polea baja'),
    ('Tríceps', 'Extensión de tríceps en polea con soga'),
    ('Tríceps', 'Press francés con barra'),
    ('Tríceps', 'Tríceps copa con mancuerna'),
    ('Tríceps', 'Patada de tríceps con mancuerna'),
    ('Tríceps', 'Fondos en paralelas'),
    ('Piernas', 'Sentadilla libre con barra'),
    ('Piernas', 'Prensa a 45 grados en máquina'),
    ('Piernas', 'Sillón de cuádriceps en máquina'),
    ('Piernas', 'Camilla de isquiotibiales en máquina'),
    ('Piernas', 'Elevación de gemelos en máquina'),
    ('Glúteos', 'Elevación de pelvis con barra'),
    ('Glúteos', 'Patada de glúteo en polea baja'),
    ('Glúteos', 'Abducción de piernas en máquina'),
    ('Glúteos', 'Estocadas con mancuernas'),
    ('Glúteos', 'Peso muerto rumano con barra'),
    ('Core', 'Abdominales cortos en colchoneta'),
    ('Core', 'Elevación de piernas colgado en barra'),
    ('Core', 'Plancha isométrica en colchoneta'),
    ('Core', 'Giros rusos con disco'),
    ('Core', 'Despliegue con rueda abdominal')
) AS e (grupo, nombre)
JOIN grupo_muscular g ON g.nombre = e.grupo;
