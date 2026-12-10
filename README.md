<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/brand/kadi-logo-blanco.svg">
    <img src="docs/brand/kadi-logo-negro.svg" alt="KADI" width="320">
  </picture>
</p>

# KADI

**Alerta temprana de brotes de dengue y leptospirosis después de las inundaciones en Ecuador.**

KADI estima, con 2 a 4 semanas de anticipación, el riesgo de brote en cada provincia y las ordena según la urgencia de intervenir. Para ello cruza los casos reportados por el MSP con la lluvia (CHIRPS), la temperatura y la humedad (Open-Meteo/ERA5), la densidad poblacional y el agua estancada que detecta el radar de Sentinel-1.

**Stack:** HDFS · Kafka · Spark (batch, Structured Streaming, MLlib) · Spring Boot · React

> Proyecto final de Procesamiento Masivo de Datos — UEES.
> Karel Lázaro González Ruiz · Juan Diego Sotomayor Jiménez

## Documentación

| Documento | Contenido |
|---|---|
| [docs/BITACORA.md](docs/BITACORA.md) | **Empezar aquí.** Qué se hizo, por qué y cómo continuar |
| [docs/PLAN.md](docs/PLAN.md) | Arquitectura, modelo, dashboard, fases y cronograma |
| [docs/ENUNCIADO.md](docs/ENUNCIADO.md) | Enunciado del proyecto |
| [docs/brand/MARCA.md](docs/brand/MARCA.md) | Logo y reglas de uso |

## Requisitos

- **Git**
- **Docker Desktop** (en Windows, con WSL 2). Se recomiendan 8 GB de RAM para Docker; en una PC con menos memoria se usa el perfil ligero de `.env.example`.
- **Python 3.10 o superior**, para la ingesta. En Windows, el instalador de python.org (o `winget install Python.Python.3.12`); el Python de MSYS2 no sirve.
- **Java 17 o superior** (JDK), para compilar los jobs de Spark. Gradle no hace falta: viene con el proyecto.
- Unos **3 GB libres** en disco para los datos descargados.

## 1. Clonar y levantar el clúster

```bash
git clone https://github.com/karelgonzalezruiz/kadi-ec.git
cd kadi-ec
cp .env.example .env      # en PowerShell: Copy-Item .env.example .env
docker compose up -d
```

Al arrancar, `hdfs-init` y `kafka-init` crean automáticamente las zonas `/raw`, `/processed` y `/models` en HDFS y los tópicos de Kafka. La primera vez Docker descarga las imágenes (unos 3 GB).

| Servicio | URL |
|---|---|
| HDFS NameNode | http://localhost:9870 |
| Spark Master | http://localhost:8080 |
| Spark History Server | http://localhost:18080 |
| Kafka UI | http://localhost:8090 |
| Kafka (desde el host) | `localhost:9094` |
| PostgreSQL | `localhost:5432` (usuario y clave `kadi`) |

Para apagar: `docker compose down`. Si se agrega `-v`, también se borran los datos de HDFS, Kafka y PostgreSQL.

## 2. Ingesta de datos

Los datos no se versionan en git: se regeneran con los scripts de `ingestion/` y quedan en `data/raw/`. Un solo comando corre todo, incluida la copia a HDFS:

```powershell
# Windows (PowerShell)
powershell -ExecutionPolicy Bypass -File scripts\ingesta.ps1
```

```bash
# macOS, Linux o Git Bash
bash scripts/ingesta.sh
```

El script crea el entorno virtual `.venv`, instala las dependencias y ejecuta en orden:

| Paso | Módulo | Resultado en `data/raw/` |
|---|---|---|
| Gacetas del MSP | `ingestion.msp.descargar` | `msp/<enfermedad>/<año>/*.pdf`, `msp/manifiesto.csv` |
| Tablas por provincia | `ingestion.msp.extraer` | `msp/casos_por_gaceta.csv`, `msp/reporte_extraccion.csv` |
| Límites y población | `ingestion.cartografia.descargar` | `cartografia/ecu_adm1.geojson`, `poblacion/provincias.csv` |
| Semanas epidemiológicas | `ingestion.comun.semanas` | `calendario_semanas.csv` |
| Clima diario | `ingestion.clima.openmeteo` | `openmeteo/clima_diario.csv` |
| Validación externa | `ingestion.validacion.opendengue` | `opendengue/opendengue_ecuador.csv` |
| Control de calidad | `ingestion.validacion.reporte_msp` | `msp/calidad_extraccion.md` |
| Copia a HDFS | `infra/hdfs/cargar-raw.sh` | `/raw/...` en HDFS |

Opciones:
- `-ConEarthEngine` / `--con-earthengine`: agrega lluvia CHIRPS y agua estancada de Sentinel-1.
- `-SinDescargaMsp` / `--sin-descarga-msp`: no vuelve a bajar los PDF.
- `-SinHdfs` / `--sin-hdfs`: no copia a HDFS (útil si el clúster está apagado).

La descarga de las gacetas es incremental y los scripts de Earth Engine retoman donde quedaron, así que se pueden volver a correr sin perder trabajo.

## 3. Earth Engine (lluvia y agua estancada)

Se usa el proyecto de Google Cloud `kadi-sentinel`, registrado para uso no comercial (académico). Conserva el nombre anterior del repositorio porque el ID de un proyecto de Google Cloud no se puede cambiar.

1. Pedir acceso al proyecto: el dueño agrega la cuenta en *IAM y administración → IAM* con los roles **Earth Engine Resource Writer** y **Service Usage Consumer**. También se puede usar un proyecto propio definiendo la variable de entorno `GEE_PROJECT`.
2. Autenticarse una vez en la computadora:
   ```bash
   .venv/Scripts/earthengine authenticate     # en macOS/Linux: .venv/bin/earthengine authenticate
   ```
   El login recibe la respuesta de Google en `localhost:8085`; por eso Kafka UI usa el puerto 8090. Si algún otro programa ocupa el 8085, hay que cerrarlo antes de autenticarse.
3. Probar la conexión:
   ```bash
   .venv/Scripts/python -m ingestion.satelite.verificar_gee
   ```
4. Correr la ingesta con la opción de Earth Engine (ver la sección 2).

Para la captura del mapa de agua estancada del informe, pegar `ingestion/satelite/mapa_agua_code_editor.js` en https://code.earthengine.google.com.

## 4. Capa batch (Spark)

Con el clúster levantado y los datos en HDFS `/raw`:

```powershell
# Windows (PowerShell)
powershell -ExecutionPolicy Bypass -File scripts\batch.ps1
```

```bash
# macOS, Linux o Git Bash
bash scripts/batch.sh
```

El script compila `kadi-core`, copia el jar a `dist/` y lo ejecuta en Spark con `spark-submit` (unos 3 minutos). Deja en HDFS `/processed`, en Parquet:

| Carpeta | Contenido |
|---|---|
| `casos_semanales` | Casos de dengue y leptospirosis por provincia y semana (particionado por `anio` y `semana`) |
| `ambiente_semanal` | Temperatura, humedad, lluvia y agua estancada por provincia y semana (particionado por `anio` y `semana`) |
| `canal_endemico` | Umbral de brote (media + 2 desviaciones estándar) por enfermedad, provincia y semana |
| `features` | Tabla de variables del modelo (particionada por `anio` y `semana`) |
| `validacion_opendengue` | Total anual de dengue frente a OpenDengue |

Con `-DesdeDisco` / `--desde-disco` lee `data/raw` directamente, sin pasar por HDFS. El job queda registrado en el Spark History Server (http://localhost:18080).

## 5. Modelo (Spark MLlib)

Con la capa batch ya ejecutada:

```powershell
# Windows (PowerShell)
powershell -ExecutionPolicy Bypass -File scripts\modelo.ps1
```

```bash
# macOS, Linux o Git Bash
bash scripts/modelo.sh
```

Entrena y compara, para dengue y leptospirosis y para horizontes de 2, 3 y 4 semanas, una línea base de persistencia, regresión logística, Random Forest y GBT, con validación walk-forward (2022, 2023 y 2024) y prueba en 2025–2026 (unos 10 minutos). Deja en HDFS:

| Carpeta | Contenido |
|---|---|
| `/models/<enfermedad>/h<horizonte>` | `PipelineModel` ganador de cada enfermedad y horizonte |
| `/models/elegidos` | Modelo, umbral y variables más importantes de cada combinación (JSON) |
| `/models/metricas`, `/models/metricas_csv` | Recall, precisión, F1, F2, AUC ROC, AUC PR y anticipación de todos los modelos |
| `/processed/predicciones` | Probabilidad, nivel de riesgo y ranking de provincias por semana |

## 6. Streaming (Kafka y Spark Structured Streaming)

Con los modelos entrenados, en dos terminales:

```powershell
# Windows (PowerShell)
# terminal 1: el streaming queda escuchando Kafka (Ctrl+C para detenerlo)
powershell -ExecutionPolicy Bypass -File scripts\streaming.ps1
# terminal 2: reproduce las semanas de 2025-2026 hacia Kafka, una cada 10 segundos
powershell -ExecutionPolicy Bypass -File scripts\streaming.ps1 -Reproducir
powershell -ExecutionPolicy Bypass -File scripts\streaming.ps1 -Reproducir -Desde 2023-40 -Hasta 2024-20 -Segundos 5
```

```bash
# macOS, Linux o Git Bash
bash scripts/streaming.sh
bash scripts/streaming.sh --reproducir --desde 2023-40 --hasta 2024-20 --segundos 5
```

El reproductor publica cada semana en los tópicos `clima`, `satelite-agua` y `casos-reportados`. El streaming aplica los modelos y publica en `alertas-riesgo` la probabilidad de brote, el nivel de riesgo, el ranking y los factores principales por provincia. Los mensajes se ven en Kafka UI (http://localhost:8090).

## Estructura

```
kadi-ec/
├── docker-compose.yml     # clúster completo
├── .env.example           # memoria por máquina
├── infra/                 # configuración de Hadoop, Kafka y Spark; scripts de inicialización y carga
├── ingestion/             # scripts de ingesta (Python)
├── scripts/               # ingesta, batch, modelo y streaming con un solo comando
├── kadi-core/             # Java 17: common, batch, ml, producers y streaming
└── docs/                  # bitácora, plan, enunciado y marca
```
