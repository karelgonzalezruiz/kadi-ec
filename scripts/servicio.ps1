# Capa de servicio de KADI en Windows (PowerShell): publica en PostgreSQL/PostGIS las vistas
# que consulta la API (provincias con geometría, semanas, predicciones, métricas, modelos,
# regresión logística y variables por semana) y levanta la API.
# Requiere el modelo ya entrenado (scripts\modelo.ps1).
# Uso, desde la raiz del repositorio:
#   powershell -ExecutionPolicy Bypass -File scripts\servicio.ps1

$ErrorActionPreference = "Stop"
Set-Location (Split-Path $PSScriptRoot -Parent)

function Paso($texto) { Write-Host "`n==> $texto" -ForegroundColor Cyan }

Paso "Compilando kadi-core"
Push-Location kadi-core
& .\gradlew.bat build :kadi-serving:dist -q --console=plain
$codigo = $LASTEXITCODE
Pop-Location
if ($codigo -ne 0) { throw "Fallo la compilacion de kadi-core" }

Paso "Publicando las vistas batch en PostGIS"
& docker compose exec -T spark-master /opt/spark/bin/spark-submit `
    --class ec.kadi.serving.ServicioApp `
    --conf spark.executor.memory=1g --conf spark.driver.memory=1g `
    /opt/kadi/jobs/kadi-serving.jar
if ($LASTEXITCODE -ne 0) { throw "Fallo la capa de servicio" }

Paso "Construyendo y levantando la API"
& docker compose up -d --build api
if ($LASTEXITCODE -ne 0) { throw "No se pudo levantar la API" }

Paso "Listo. API en http://localhost:8081/api/estado"
