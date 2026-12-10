# Capa batch de KADI en Windows (PowerShell): compila kadi-core y corre el job en el cluster.
# Requiere el cluster levantado (docker compose up -d) y Java 17 o superior.
# Uso, desde la raiz del repositorio:
#   powershell -ExecutionPolicy Bypass -File scripts\batch.ps1
#   powershell -ExecutionPolicy Bypass -File scripts\batch.ps1 -DesdeDisco   # lee data/raw en vez de HDFS /raw

param(
    [switch]$DesdeDisco
)

$ErrorActionPreference = "Stop"
Set-Location (Split-Path $PSScriptRoot -Parent)

function Paso($texto) { Write-Host "`n==> $texto" -ForegroundColor Cyan }

Paso "Compilando kadi-core"
Push-Location kadi-core
& .\gradlew.bat build :kadi-batch:dist -q --console=plain
$codigo = $LASTEXITCODE
Pop-Location
if ($codigo -ne 0) { throw "Fallo la compilacion de kadi-core" }

Paso "Ejecutando la capa batch en Spark (/raw -> /processed)"
$argumentos = @("exec", "-T", "spark-master", "/opt/spark/bin/spark-submit",
    "--class", "ec.kadi.batch.BatchApp",
    "--conf", "spark.executor.memory=2g",
    "/opt/kadi/jobs/kadi-batch.jar")
if ($DesdeDisco) { $argumentos += @("--raw", "file:///data/raw") }
& docker compose @argumentos
if ($LASTEXITCODE -ne 0) { throw "Fallo el job batch" }

Paso "Listo. Resultados en HDFS /processed (http://localhost:9870)"
