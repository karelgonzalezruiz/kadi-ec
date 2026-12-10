# Fase 3 de KADI en Windows (PowerShell): compila kadi-core y entrena los modelos en el cluster.
# Requiere el cluster levantado y la capa batch ya ejecutada (scripts\batch.ps1).
# Uso, desde la raiz del repositorio:
#   powershell -ExecutionPolicy Bypass -File scripts\modelo.ps1

$ErrorActionPreference = "Stop"
Set-Location (Split-Path $PSScriptRoot -Parent)

function Paso($texto) { Write-Host "`n==> $texto" -ForegroundColor Cyan }

Paso "Compilando kadi-core"
Push-Location kadi-core
& .\gradlew.bat build :kadi-ml:dist -q --console=plain
$codigo = $LASTEXITCODE
Pop-Location
if ($codigo -ne 0) { throw "Fallo la compilacion de kadi-core" }

Paso "Entrenando y evaluando modelos en Spark (10-15 min)"
& docker compose exec -T spark-master /opt/spark/bin/spark-submit `
    --class ec.kadi.ml.MlApp `
    --conf spark.executor.memory=2g --conf spark.driver.memory=2g `
    /opt/kadi/jobs/kadi-ml.jar
if ($LASTEXITCODE -ne 0) { throw "Fallo el entrenamiento" }

Paso "Listo. Modelos y metricas en HDFS /models; predicciones en /processed/predicciones"
