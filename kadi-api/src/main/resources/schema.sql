-- Tabla propia de la API: historial de alertas recibidas de Kafka (alertas-riesgo).
-- Las vistas batch (provincia, semana_provincia, prediccion, metrica, modelo_elegido)
-- las crea y llena kadi-serving.

CREATE TABLE IF NOT EXISTS alerta (
    id             BIGSERIAL PRIMARY KEY,
    recibida       TIMESTAMPTZ NOT NULL,
    generado       TEXT,
    enfermedad     TEXT NOT NULL,
    horizonte      INTEGER NOT NULL,
    cod_provincia  VARCHAR(2) NOT NULL,
    provincia      TEXT,
    anio           INTEGER NOT NULL,
    semana         INTEGER NOT NULL,
    probabilidad   DOUBLE PRECISION NOT NULL,
    nivel          TEXT NOT NULL,
    ranking        INTEGER NOT NULL,
    factores       TEXT[] NOT NULL DEFAULT '{}',
    casos          DOUBLE PRECISION,
    modelo         TEXT,
    umbral         DOUBLE PRECISION
);

CREATE INDEX IF NOT EXISTS alerta_enfermedad_provincia ON alerta (enfermedad, cod_provincia, id DESC);
