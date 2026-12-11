# Ingesta completa de KADI en Windows (PowerShell).
# Uso, desde la raiz del repositorio:
#   powershell -ExecutionPolicy Bypass -File scripts\ingesta.ps1
#   powershell -ExecutionPolicy Bypass -File scripts\ingesta.ps1 -ConEarthEngine
#   powershell -ExecutionPolicy Bypass -File scripts\ingesta.ps1 -SinDescargaMsp

param(
    [switch]$ConEarthEngine,
    [switch]$SinDescargaMsp,
    [switch]$SinHdfs
)

$ErrorActionPreference = "Stop"
$env:PYTHONUTF8 = "1"
Set-Location (Split-Path $PSScriptRoot -Parent)

function Paso($texto) { Write-Host "`n==> $texto" -ForegroundColor Cyan }
function Ejecutar($exe, $argumentos) {
    & $exe @argumentos
    if ($LASTEXITCODE -ne 0) { throw "Fallo: $exe $($argumentos -join ' ')" }
}

$py = ".venv\Scripts\python.exe"
if (-not (Test-Path $py)) {
    Paso "Creando entorno virtual de Python (.venv)"
    if (Get-Command py -ErrorAction SilentlyContinue) { Ejecutar "py" @("-m", "venv", ".venv") }
    else { Ejecutar "python" @("-m", "venv", ".venv") }
}
Paso "Instalando dependencias"
Ejecutar $py @("-m", "pip", "install", "-q", "-r", "ingestion\requirements.txt")

if (-not $SinDescargaMsp) {
    Paso "Descargando gacetas del MSP (unos 800 MB, puede tardar 15-30 min)"
    Ejecutar $py @("-m", "ingestion.msp.descargar", "--desde", "2020", "--hasta", "2026")
}
Paso "Extrayendo tablas de las gacetas (15-25 min)"
Ejecutar $py @("-m", "ingestion.msp.extraer")

Paso "Cartografia, poblacion y densidad"
Ejecutar $py @("-m", "ingestion.cartografia.descargar")

Paso "Calendario de semanas epidemiologicas"
Ejecutar $py @("-m", "ingestion.comun.semanas")

Paso "Clima diario (Open-Meteo)"
Ejecutar $py @("-m", "ingestion.clima.openmeteo")

Paso "OpenDengue (validacion)"
Ejecutar $py @("-m", "ingestion.validacion.opendengue")

Paso "Reporte de calidad de la extraccion"
Ejecutar $py @("-m", "ingestion.validacion.reporte_msp")

if ($ConEarthEngine) {
    Paso "Lluvia CHIRPS (Earth Engine)"
    Ejecutar $py @("-m", "ingestion.satelite.gee_semanal", "--fuente", "chirps")
    Paso "Lluvia CHIRPS reciente (UCSB)"
    Ejecutar $py @("-m", "ingestion.satelite.chirps_ucsb")
    Paso "Agua estancada Sentinel-1 (Earth Engine)"
    Ejecutar $py @("-m", "ingestion.satelite.gee_semanal", "--fuente", "sentinel1")
}

if (-not $SinHdfs) {
    Paso "Copiando data\raw a HDFS (/raw)"
    Ejecutar "docker" @("compose", "exec", "-T", "namenode", "bash", "/opt/kadi/hdfs/cargar-raw.sh")
}

Write-Host "`nIngesta terminada." -ForegroundColor Green
