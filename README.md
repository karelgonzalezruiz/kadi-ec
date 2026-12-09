<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/brand/kadi-logo-blanco.svg">
    <img src="docs/brand/kadi-logo-negro.svg" alt="KADI" width="320">
  </picture>
</p>

# KADI Sentinel EC

Sistema de alerta temprana de brotes de dengue y leptospirosis post-inundación en Ecuador. Integra datos epidemiológicos del MSP, lluvia (CHIRPS), clima (Open-Meteo/ERA5) y agua estancada detectada con Sentinel-1 para estimar el riesgo de brote por provincia con 2 a 4 semanas de anticipación.

**Stack:** HDFS · Kafka · Spark (batch, Structured Streaming, MLlib) · Spring Boot · React

> Proyecto final de Procesamiento Masivo de Datos — UEES.
> Karel Lázaro González Ruiz · Juan Diego Sotomayor Jiménez

## Estado

En desarrollo. El plan completo está en [docs/PLAN.md](docs/PLAN.md) y el enunciado en [docs/ENUNCIADO.md](docs/ENUNCIADO.md).

## Despliegue

Requisitos: Docker Desktop (con WSL 2 en Windows) y al menos 8 GB de RAM asignados a Docker para el perfil completo.

```bash
git clone https://github.com/karelgonzalezruiz/kadi-sentinel-ec.git
cd kadi-sentinel-ec
cp .env.example .env      # ajustar memoria según la máquina
docker compose up -d
```

Al arrancar, los contenedores `hdfs-init` y `kafka-init` crean automáticamente las zonas `/raw`, `/processed` y `/models` en HDFS y los tópicos de Kafka.

| Servicio | URL |
|---|---|
| HDFS NameNode | http://localhost:9870 |
| Spark Master | http://localhost:8080 |
| Spark History Server | http://localhost:18080 |
| Kafka UI | http://localhost:8085 |
| Kafka (desde el host) | `localhost:9094` |
| PostgreSQL | `localhost:5432` |

Para apagar: `docker compose down` (agregar `-v` borra también los datos de HDFS, Kafka y PostgreSQL).

## Ingesta de datos

Los scripts de ingesta están en `ingestion/` (Python 3.12+). Dejan los archivos en `data/raw/` y después se copian a HDFS.

```bash
python -m venv .venv
.venv/Scripts/pip install -r ingestion/requirements.txt     # en Linux/macOS: .venv/bin/pip

# 1. Gacetas del MSP (dengue y leptospirosis) y extracción de las tablas por provincia
.venv/Scripts/python -m ingestion.msp.descargar --desde 2020 --hasta 2026
.venv/Scripts/python -m ingestion.msp.extraer

# 2. Límites provinciales, población y densidad
.venv/Scripts/python -m ingestion.cartografia.descargar

# 3. Calendario de semanas epidemiológicas
.venv/Scripts/python -m ingestion.comun.semanas

# 4. Clima diario (Open-Meteo / ERA5)
.venv/Scripts/python -m ingestion.clima.openmeteo

# 5. Lluvia (CHIRPS) y agua estancada (Sentinel-1) en Google Earth Engine
.venv/Scripts/earthengine authenticate          # solo la primera vez
.venv/Scripts/python -m ingestion.satelite.gee_semanal --fuente chirps
.venv/Scripts/python -m ingestion.satelite.gee_semanal --fuente sentinel1

# 6. Copiar todo a HDFS (/raw)
docker compose exec namenode bash /opt/kadi/hdfs/cargar-raw.sh
```

El detalle de cada fuente, la fecha de corte y las decisiones tomadas están en [docs/BITACORA.md](docs/BITACORA.md).
