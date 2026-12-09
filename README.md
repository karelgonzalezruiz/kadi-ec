<p align="center">
  <img src="docs/brand/kadi-logo.svg" alt="KADI Sentinel EC" width="420">
</p>

# KADI Sentinel EC

Sistema de alerta temprana de brotes de dengue y leptospirosis post-inundación en Ecuador. Integra datos epidemiológicos del MSP, lluvia (CHIRPS), clima (Open-Meteo/ERA5) y agua estancada detectada con Sentinel-1 para estimar el riesgo de brote por provincia con 2 a 4 semanas de anticipación.

**Stack:** HDFS · Kafka · Spark (batch, Structured Streaming, MLlib) · Spring Boot · React

> Proyecto final de Procesamiento Masivo de Datos — UEES.
> Karel Lázaro González Ruiz · Juan Diego Sotomayor Jiménez

## Estado

En desarrollo. El plan completo está en [docs/PLAN.md](docs/PLAN.md) y el enunciado en [docs/ENUNCIADO.md](docs/ENUNCIADO.md).

## Despliegue

Pendiente. Todo el clúster se levantará con:

```bash
docker compose up -d
```
