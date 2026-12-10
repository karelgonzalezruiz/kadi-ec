# Capa de velocidad de KADI en Windows (PowerShell).
# Requiere el cluster levantado y los modelos entrenados (scripts\modelo.ps1).
#
# Terminal 1, el streaming (queda escuchando; Ctrl+C para detenerlo):
#   powershell -ExecutionPolicy Bypass -File scripts\streaming.ps1
# Terminal 2, el reproductor del historico hacia Kafka:
#   powershell -ExecutionPolicy Bypass -File scripts\streaming.ps1 -Reproducir
#   powershell -ExecutionPolicy Bypass -File scripts\streaming.ps1 -Reproducir -Desde 2023-40 -Segundos 5
# Las alertas se ven en Kafka UI (http://localhost:8090), topico alertas-riesgo.

param(
    [switch]$Reproducir,
    [string]$Desde = "2025-1",
    [string]$Hasta = "2099-53",
    [double]$Segundos = 10
)

$ErrorActionPreference = "Stop"
Set-Location (Split-Path $PSScriptRoot -Parent)

function Paso($texto) { Write-Host "`n==> $texto" -ForegroundColor Cyan }

if ($Reproducir) {
    if (-not (Test-Path dist\kadi-producers.jar)) { throw "Falta dist\kadi-producers.jar; corre primero scripts\streaming.ps1" }
    Paso "Reproduciendo $Desde a $Hasta hacia Kafka (una semana cada $Segundos s)"
    & docker compose exec -T spark-master /opt/spark/bin/spark-submit `
        --conf spark.cores.max=2 --class ec.kadi.producers.ReplayApp `
        /opt/kadi/jobs/kadi-producers.jar --desde $Desde --hasta $Hasta --segundos $Segundos
    if ($LASTEXITCODE -ne 0) { throw "Fallo el reproductor" }
    exit 0
}

Paso "Compilando kadi-core"
Push-Location kadi-core
& .\gradlew.bat build :kadi-producers:dist :kadi-streaming:dist -q --console=plain
$codigo = $LASTEXITCODE
Pop-Location
if ($codigo -ne 0) { throw "Fallo la compilacion de kadi-core" }

Paso "Streaming: Kafka -> modelos -> alertas-riesgo (Ctrl+C para detener)"
& docker compose exec -T spark-master /opt/spark/bin/spark-submit `
    --packages org.apache.spark:spark-sql-kafka-0-10_2.12:3.5.10 `
    --conf spark.jars.ivy=/tmp/.ivy2 `
    --conf spark.executor.memory=1g --conf spark.cores.max=4 `
    --class ec.kadi.streaming.StreamingApp `
    /opt/kadi/jobs/kadi-streaming.jar
