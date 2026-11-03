-- Parte 15a-3 (engagement): resumen semanal del alumno. Es una foto de una semana ya cerrada: se calcula en cada
-- lectura hasta 2 dias despues del cierre; desde el miercoles se guarda (INSERT ... ON CONFLICT DO NOTHING) y no se
-- recalcula aunque lleguen datos tarde. La fila es historica: se rechaza UPDATE y DELETE como en V5, V8 y V11.
-- No guarda el peso ni su variacion: es un dato de salud y se calcula en cada lectura (D-163, RNF-29).

CREATE TABLE resumen_semanal (
    id                  UUID           PRIMARY KEY,
    alumno_id           UUID           NOT NULL,
    -- lunes de la semana en la zona horaria del alumno
    semana_inicio       DATE           NOT NULL,
    entrenamientos      INTEGER        NOT NULL,
    series              INTEGER        NOT NULL,
    -- suma de peso por repeticiones de las series de esos entrenamientos
    volumen_kg          NUMERIC(14,2)  NOT NULL,
    comidas_registradas INTEGER        NOT NULL,
    -- comidas que el plan vigente al calcular asigna en los 7 dias
    comidas_asignadas   INTEGER        NOT NULL,
    racha_al_cierre     INTEGER        NOT NULL,
    calculado_en        TIMESTAMPTZ    NOT NULL,
    CONSTRAINT fk_resumen_semanal_alumno FOREIGN KEY (alumno_id) REFERENCES alumno (id),
    CONSTRAINT uq_resumen_semanal_semana UNIQUE (alumno_id, semana_inicio),
    CONSTRAINT ck_resumen_semanal_entrenamientos CHECK (entrenamientos >= 0),
    CONSTRAINT ck_resumen_semanal_series CHECK (series >= 0),
    CONSTRAINT ck_resumen_semanal_volumen CHECK (volumen_kg >= 0),
    CONSTRAINT ck_resumen_semanal_comidas_registradas CHECK (comidas_registradas >= 0),
    CONSTRAINT ck_resumen_semanal_comidas_asignadas CHECK (comidas_asignadas >= 0),
    CONSTRAINT ck_resumen_semanal_racha CHECK (racha_al_cierre >= 0)
);

CREATE TRIGGER tg_resumen_semanal_inmutable BEFORE UPDATE OR DELETE ON resumen_semanal
    FOR EACH ROW EXECUTE FUNCTION rechazar_cambio_de_historico();
