-- Vistas de la capa de servicio (las llena ServicioApp desde HDFS; la API solo las lee).
-- Cada carga vacía las tablas (TRUNCATE) y las vuelve a llenar, sin perder índices.

CREATE EXTENSION IF NOT EXISTS postgis;

CREATE TABLE IF NOT EXISTS provincia (
    cod_provincia     VARCHAR(2) PRIMARY KEY,
    nombre            TEXT NOT NULL,
    region            TEXT NOT NULL,
    poblacion         BIGINT,
    area_km2          DOUBLE PRECISION,
    densidad_hab_km2  DOUBLE PRECISION,
    lat               DOUBLE PRECISION,
    lon               DOUBLE PRECISION,
    geojson           TEXT,
    geom              geometry(MultiPolygon, 4326)
);

CREATE TABLE IF NOT EXISTS semana_provincia (
    enfermedad          TEXT NOT NULL,
    cod_provincia       VARCHAR(2) NOT NULL,
    anio                INTEGER NOT NULL,
    semana              INTEGER NOT NULL,
    idx                 INTEGER NOT NULL,
    inicio              DATE,
    fin                 DATE,
    casos               DOUBLE PRECISION,
    tasa_100k           DOUBLE PRECISION,
    media               DOUBLE PRECISION,
    umbral              DOUBLE PRECISION,
    brote               INTEGER,
    lluvia_mm           DOUBLE PRECISION,
    lluvia_fuente       TEXT,
    lluvia_anomalia     DOUBLE PRECISION,
    temp_media_c        DOUBLE PRECISION,
    humedad_media_pct   DOUBLE PRECISION,
    agua_estancada_pct  DOUBLE PRECISION,
    estimada            BOOLEAN,
    PRIMARY KEY (enfermedad, cod_provincia, anio, semana)
);
-- semanas sin gaceta del MSP: los casos se interpolan entre los acumulados publicados
ALTER TABLE semana_provincia ADD COLUMN IF NOT EXISTS estimada BOOLEAN;
CREATE INDEX IF NOT EXISTS semana_provincia_idx ON semana_provincia (enfermedad, idx);

CREATE TABLE IF NOT EXISTS prediccion (
    enfermedad     TEXT NOT NULL,
    horizonte      INTEGER NOT NULL,
    cod_provincia  VARCHAR(2) NOT NULL,
    anio           INTEGER NOT NULL,
    semana         INTEGER NOT NULL,
    idx            INTEGER NOT NULL,
    modelo         TEXT NOT NULL,
    probabilidad   DOUBLE PRECISION NOT NULL,
    nivel          TEXT NOT NULL,
    ranking        INTEGER NOT NULL,
    brote_real     DOUBLE PRECISION,
    PRIMARY KEY (enfermedad, horizonte, cod_provincia, anio, semana)
);
CREATE INDEX IF NOT EXISTS prediccion_semana ON prediccion (enfermedad, horizonte, idx);

CREATE TABLE IF NOT EXISTS metrica (
    enfermedad            TEXT NOT NULL,
    horizonte             INTEGER NOT NULL,
    modelo                TEXT NOT NULL,
    conjunto              TEXT NOT NULL,
    ganador               BOOLEAN NOT NULL,
    umbral                DOUBLE PRECISION,
    recall                DOUBLE PRECISION,
    precision             DOUBLE PRECISION,
    f1                    DOUBLE PRECISION,
    f2                    DOUBLE PRECISION,
    auc_roc               DOUBLE PRECISION,
    auc_pr                DOUBLE PRECISION,
    vp                    BIGINT,
    fp                    BIGINT,
    fn                    BIGINT,
    vn                    BIGINT,
    tasa_alertas          DOUBLE PRECISION,
    episodios             INTEGER,
    detectados            INTEGER,
    anticipacion_semanas  DOUBLE PRECISION,
    configuracion         TEXT,
    precision_alto        DOUBLE PRECISION,
    PRIMARY KEY (enfermedad, horizonte, modelo, conjunto)
);
ALTER TABLE metrica ADD COLUMN IF NOT EXISTS configuracion TEXT;
ALTER TABLE metrica ADD COLUMN IF NOT EXISTS precision_alto DOUBLE PRECISION;

CREATE TABLE IF NOT EXISTS modelo_elegido (
    enfermedad    TEXT NOT NULL,
    horizonte     INTEGER NOT NULL,
    modelo        TEXT NOT NULL,
    umbral        DOUBLE PRECISION NOT NULL,
    ruta          TEXT,
    importancias  TEXT,
    PRIMARY KEY (enfermedad, horizonte)
);

-- Regresión logística de producción como datos (JSON): la API la evalúa para explicar
-- cada predicción y para el simulador, sin Spark.
CREATE TABLE IF NOT EXISTS modelo_lineal (
    enfermedad  TEXT NOT NULL,
    horizonte   INTEGER NOT NULL,
    definicion  TEXT NOT NULL,
    PRIMARY KEY (enfermedad, horizonte)
);

-- Variables del modelo de cada provincia y semana (JSON nombre → valor, sin imputar).
CREATE TABLE IF NOT EXISTS variables_semana (
    enfermedad     TEXT NOT NULL,
    cod_provincia  VARCHAR(2) NOT NULL,
    anio           INTEGER NOT NULL,
    semana         INTEGER NOT NULL,
    region         TEXT,
    valores        TEXT NOT NULL,
    PRIMARY KEY (enfermedad, cod_provincia, anio, semana)
);
