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

-- Mensajes rechazados por la validación (dead letter queue ingesta-errores), de
-- kadi-streaming, de los productores y de la propia API.
CREATE TABLE IF NOT EXISTS ingesta_error (
    id         BIGSERIAL PRIMARY KEY,
    recibido   TIMESTAMPTZ NOT NULL,
    detectado  TEXT,
    origen     TEXT,
    topico     TEXT,
    motivo     TEXT NOT NULL,
    mensaje    TEXT
);

-- Chats de Telegram que pidieron los avisos con /suscribir; /cancelar borra la fila.
CREATE TABLE IF NOT EXISTS suscriptor (
    chat  TEXT PRIMARY KEY,
    desde TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Textos que redactó el modelo de lenguaje (explicaciones por provincia y análisis del boletín).
-- La clave es la huella del modelo, sus instrucciones y los hechos: con datos nuevos cambia y se redacta otra vez.
CREATE TABLE IF NOT EXISTS redaccion (
    clave   TEXT PRIMARY KEY,
    texto   TEXT NOT NULL,
    modelo  TEXT,
    creada  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- la tabla la publica Spark; en bases creadas antes de esta columna hay que agregarla
ALTER TABLE IF EXISTS metrica ADD COLUMN IF NOT EXISTS precision_alto double precision;
