# KADI en Windows. Se usa con kadi.cmd, desde la raíz del repositorio:
#   kadi encender | apagar | estado | registro | reproducir [desde] [hasta] [segundos] | actualizar | construir
param([string]$Orden = "", [Parameter(ValueFromRemainingArguments = $true)][string[]]$Resto = @())

Set-Location (Split-Path $PSScriptRoot -Parent)
[Console]::OutputEncoding = [Text.Encoding]::UTF8
$WEB = "http://localhost:8082"

function Decir($texto, $color = "Cyan") { Write-Host $texto -ForegroundColor $color }

function Compose {
    & docker compose @args
    if ($LASTEXITCODE -ne 0) { throw "Falló: docker compose $args" }
}

function Docker-Responde {
    & cmd /c "docker info >nul 2>nul"
    return $LASTEXITCODE -eq 0
}

function Abrir-Docker {
    if (Docker-Responde) { return }
    $exe = Join-Path $env:ProgramFiles "Docker\Docker\Docker Desktop.exe"
    if (-not (Test-Path $exe)) { throw "Instala Docker Desktop y vuelve a intentarlo: https://www.docker.com/products/docker-desktop" }
    Decir "Abriendo Docker Desktop..."
    Start-Process $exe
    foreach ($i in 1..90) {
        Start-Sleep 2
        if (Docker-Responde) { return }
    }
    throw "Docker Desktop no respondió en 3 minutos"
}

function Preparar-Configuracion {
    if (Test-Path .env) { return }
    $texto = [IO.File]::ReadAllText("$PWD\.env.example")
    if (Get-Command nvidia-smi -ErrorAction SilentlyContinue) {
        Decir "Hay una GPU NVIDIA: se activa Ollama (descarga 5,2 GB la primera vez)."
        $texto = $texto -replace "(?m)^COMPOSE_PROFILES=completo\r?$", "COMPOSE_PROFILES=completo,llm`nCOMPOSE_PATH_SEPARATOR=,`nCOMPOSE_FILE=docker-compose.yml,docker-compose.gpu.yml"
    }
    [IO.File]::WriteAllText("$PWD\.env", $texto)
    Decir "Configuración creada en .env"
}

function Leer-Estado {
    $e = & cmd /c "docker compose exec -T motor cat /tmp/kadi-estado 2>nul"
    if ($e) { return [string]$e } else { return "El motor está arrancando" }
}

function Encender {
    $reloj = [Diagnostics.Stopwatch]::StartNew()
    Abrir-Docker
    Preparar-Configuracion
    Decir "Encendiendo KADI..."
    Compose --progress quiet up -d --remove-orphans
    foreach ($i in 1..90) {
        try { if ((Invoke-WebRequest "$WEB/api/alertas" -UseBasicParsing -TimeoutSec 3).StatusCode -eq 200) { break } } catch { Start-Sleep 1 }
    }
    Decir "Web lista en $([int]$reloj.Elapsed.TotalSeconds) s: $WEB" Green
    foreach ($i in 1..60) {
        $e = Leer-Estado
        if ($e -like "Listo*" -or $e -match "^(Ingesta|Copiando|Preparando|Entrenando|Publicando|Se detuvo)") { break }
        Start-Sleep 1
    }
    if ($e -like "Listo*") { Decir "Streaming listo en $([int]$reloj.Elapsed.TotalSeconds) s." Green }
    else { Decir "$e. Sigue solo en segundo plano; míralo con: kadi estado" Yellow }
}

function Apagar {
    if (-not (Docker-Responde)) { Decir "Docker ya está apagado."; return }
    $reloj = [Diagnostics.Stopwatch]::StartNew()
    Compose --progress quiet stop
    Decir "KADI apagado en $([int]$reloj.Elapsed.TotalSeconds) s. Los datos quedan guardados." Green
}

function Estado {
    if (-not (Docker-Responde)) { Decir "Docker está apagado."; return }
    Compose ps --format "table {{.Service}}\t{{.Status}}"
    Decir "`n$(Leer-Estado)"
}

function Ejecutar($orden) {
    switch ($orden) {
        "encender" { Encender }
        "apagar" { Apagar }
        "estado" { Estado }
        "registro" { Compose logs -f --tail 80 motor }
        "reproducir" {
            # En .NET un array vacío o nulo no se puede expandir con @
            $p = @($Resto | Where-Object { $_ })
            & docker compose exec -T motor /opt/kadi/venv/bin/python /opt/kadi/motor.py reproducir @p
        }
        "actualizar" {
            Abrir-Docker
            Decir "Baja los datos nuevos, reentrena y publica. Tarda alrededor de una hora; la web sigue funcionando."
            Compose stop motor
            try { Compose run --rm --no-deps motor actualizar } finally { Compose up -d motor }
        }
        "construir" {
            Abrir-Docker
            Preparar-Configuracion
            Compose build
            Encender
        }
        default { throw "No conozco '$orden'. Usa: encender, apagar, estado, registro, reproducir, actualizar o construir" }
    }
}

try {
    if ($Orden) { Ejecutar $Orden.ToLower(); exit 0 }
    Decir "KADI`n  1  Encender`n  2  Apagar`n  3  Estado"
    switch (Read-Host "Elige") {
        "1" { Ejecutar "encender"; Start-Process $WEB }
        "2" { Ejecutar "apagar" }
        "3" { Ejecutar "estado" }
    }
    Read-Host "Enter para cerrar" | Out-Null
} catch {
    Decir $_.Exception.Message Red
    if (-not $Orden) { Read-Host "Enter para cerrar" | Out-Null }
    exit 1
}
