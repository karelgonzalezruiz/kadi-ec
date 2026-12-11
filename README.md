<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/brand/kadi-logo-blanco.svg">
    <img src="docs/brand/kadi-logo-negro.svg" alt="KADI" width="320">
  </picture>
</p>

# KADI

**Alerta temprana de brotes de dengue y leptospirosis después de las inundaciones en Ecuador.**

KADI estima, con 2 a 4 semanas de anticipación, el riesgo de brote en cada provincia y las ordena según la urgencia de intervenir. Para ello cruza los casos reportados por el MSP con la lluvia (CHIRPS), la temperatura y la humedad (Open-Meteo/ERA5), la densidad poblacional y el agua estancada que detecta el radar de Sentinel-1.

**Stack:** HDFS · Kafka · Spark (batch, Structured Streaming, MLlib) · Spring Boot

> Proyecto final de Procesamiento Masivo de Datos — UEES.
> Karel Lázaro González Ruiz · Juan Diego Sotomayor Jiménez

## Requisitos

- **Git**
- **Docker Desktop** (en Windows, con WSL 2). Se recomiendan 8 GB de RAM para Docker; en una PC con menos memoria se usa el perfil ligero de `.env.example`. No hace falta tarjeta gráfica.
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

### Fecha de corte de los datos

Los datos del MSP son preliminares y pueden cambiar en revisiones posteriores. KADI usa las gacetas **descargadas el 9 de diciembre de 2026**:

| Fuente | Datos hasta |
|---|---|
| Dengue (MSP) | SE 48 de 2026 (5 de diciembre de 2026) |
| Leptospirosis (MSP) | SE 47 de 2026 (28 de noviembre de 2026) |
| Temperatura y humedad (Open-Meteo) | 2 de diciembre de 2026 |
| Agua estancada (Sentinel-1) | SE 48 de 2026 |
| Lluvia (CHIRPS, copia de Earth Engine) | SE 24 de 2026 (20 de junio de 2026) |

La copia de CHIRPS en Earth Engine se publica con meses de retraso: desde la SE 25 de 2026 la lluvia sale de Open-Meteo, ajustada a la escala de CHIRPS en cada provincia. Si se vuelve a correr la ingesta, estas fechas avanzan.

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
| `canal_endemico` | Umbral de brote (media + 2 desviaciones estándar) por enfermedad, provincia y semana; además, hacen falta al menos 2 casos |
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

Para dengue y leptospirosis y horizontes de 2, 3 y 4 semanas (unos 20 minutos):

1. **Ajuste de hiperparámetros** de regresión logística, Random Forest y GBT con validación walk-forward (2022, 2023 y 2024).
2. **Comparación** de la línea base de persistencia, los tres modelos ajustados y un **ensamble** que promedia sus probabilidades; gana el de mayor AUC PR en validación, y se informa la prueba fuera de muestra con 2025–2026.
3. **Modelo de producción:** la configuración ganadora se reentrena con todas las semanas con etiqueta y es la que usan el dashboard y el streaming.
4. Si MLflow está levantado (perfil `completo`), cada corrida queda registrada en http://localhost:5000.

Deja en HDFS:

| Carpeta | Contenido |
|---|---|
| `/models/<enfermedad>/h<horizonte>/<modelo>` | `PipelineModel` de producción (uno, o tres si gana el ensamble) |
| `/models/elegidos` | Modelo, umbral, calibración, componentes y variables más importantes de cada combinación (JSON) |
| `/models/lineal` | Regresión logística de producción como datos, para explicar predicciones y simular escenarios |
| `/models/metricas`, `/models/metricas_csv` | Recall, precisión, F1, F2, AUC ROC, AUC PR, tasa de alertas y anticipación de todos los modelos |
| `/models/ajustes_csv` | AUC PR de validación de cada configuración probada |
| `/processed/predicciones` | Probabilidad, nivel de riesgo (alto desde 50 %, medio desde 15 %) y ranking de provincias por semana |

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

El reproductor publica cada semana en los tópicos `clima`, `satelite-agua` y `casos-reportados`. El streaming valida cada mensaje, aplica los modelos y publica en `alertas-riesgo` la probabilidad de brote, el nivel de riesgo, el ranking y los factores principales por provincia. Los mensajes ilegibles, con valores imposibles (provincia desconocida, casos negativos, humedad sobre 100 %…) o de una semana que todavía no pasó por el batch no entran al modelo: van al tópico `ingesta-errores` (*dead letter queue*) con el motivo. Los mensajes se ven en Kafka UI (http://localhost:8090).

## 7. Capa de servicio y API

```powershell
# Windows (PowerShell)
powershell -ExecutionPolicy Bypass -File scripts\servicio.ps1
```

```bash
# macOS, Linux o Git Bash
bash scripts/servicio.sh
```

Publica en PostgreSQL/PostGIS las vistas batch (provincias con su geometría, semanas, predicciones, métricas, modelos, la regresión logística y las variables de cada semana) y levanta la API (Spring Boot WebFlux, arquitectura hexagonal) en http://localhost:8081. La API consume `alertas-riesgo` e `ingesta-errores` de Kafka y guarda el historial.

| Endpoint | Qué devuelve |
|---|---|
| `GET /api/estado` | Última semana con datos y con predicción, provincias y alertas registradas |
| `GET /api/provincias` | Límites provinciales (GeoJSON) |
| `GET /api/semanas?enfermedad=` | Semanas con datos |
| `GET /api/riesgo?enfermedad=&horizonte=&anio=&semana=` | Riesgo de las 24 provincias (sin semana: la última) |
| `GET /api/series?enfermedad=&provincia=&desde=&hasta=` | Serie semanal de casos, umbral, lluvia y agua (sin provincia: el país) |
| `GET /api/metricas`, `GET /api/modelos` | Métricas de todos los modelos y ganadores con sus variables más importantes |
| `GET /api/metricas/curvas?enfermedad=&horizonte=` | Curvas ROC y precisión-recall del ganador (validación y prueba) |
| `GET /api/resumen?enfermedad=` | Casos nacionales por año, semanas con brote y pico de provincias en brote |
| `GET /api/explicacion?provincia=` | Aporte de cada variable al riesgo de la provincia (regresión logística) |
| `GET /api/explicacion/texto?provincia=` | La misma explicación redactada por Ollama |
| `GET /api/simulador?provincia=&factor_lluvia=&agua_pct=&delta_temperatura=&delta_humedad=` | Riesgo con otro escenario de clima («¿y si llueve el doble?») |
| `GET /api/boletin?anio=&semana=` | Boletín epidemiológico semanal en PDF: dengue, leptospirosis y la tabla de las 24 provincias |
| `POST /api/chat` | Chat analista: `{"mensajes":[{"rol":"usuario","texto":"¿Qué provincia tiene más riesgo?"}]}` |
| `GET /api/alertas`, `GET /api/alertas/en-vivo` (SSE), `ws://localhost:8081/ws/alertas` | Historial y alertas en tiempo real |
| `GET /api/ingesta/errores`, `GET /api/ingesta/resumen` | Mensajes rechazados por la validación |

## 8. Modelo de lenguaje local (Ollama)

Es opcional y viene apagado. Se activa en `.env` con `COMPOSE_PROFILES=completo,llm`: Docker Compose levanta Ollama y descarga `qwen3.5:4b-q8_0` (5,2 GB). Funciona con el procesador, aunque lento; con una GPU NVIDIA de 8 GB, agregue las dos líneas que indica `.env.example`. Se usa para:

- **explicar cada alerta** en un párrafo,
- **redactar el resumen** del boletín semanal,
- el **chat analista**, que responde consultando la API con *function calling*.

Ningún texto puede traer cifras inventadas: la API compara cada número que escribe el modelo con los datos que le entregó. Si alguno no aparece, usa una plantilla fija (explicación y boletín) o marca la respuesta como no verificada (chat). Sin Ollama, las explicaciones y el boletín usan las plantillas, y el chat avisa que no está disponible.

## 9. Bot de Telegram

1. Cree un bot con [@BotFather](https://t.me/BotFather) y copie el token en `TELEGRAM_TOKEN` de `.env`.
2. Escríbale `/start` al bot (o agréguelo a un grupo) y copie el id del chat en `TELEGRAM_CHAT_ID`; se obtiene en `https://api.telegram.org/bot<token>/getUpdates`.
3. Reinicie la API: `docker compose up -d api`. Al arrancar, la API configura el menú de comandos y la descripción del bot.
4. Foto de perfil: en @BotFather, `/setuserpic`, elija el bot y envíe `docs/brand/kadi-bot-avatar.png` (se genera con `informe/avatar_bot.py`).

| Comando | Respuesta |
|---|---|
| `/riesgo` | Las 5 provincias con más riesgo de dengue y las 5 de leptospirosis, con su nivel (alto, medio o bajo) y la semana del pronóstico |
| `/riesgo d`, `/riesgo l` | Solo dengue o solo leptospirosis |
| `/explica Guayas` | Por qué la provincia tiene ese riesgo, redactado por Qwen (`/explica Guayas d` para una sola enfermedad); sirve para las 24 provincias, con o sin tildes |
| `/alertas` | Provincias en riesgo alto según las últimas alertas, con el porcentaje y las dos razones que más pesan |
| `/suscribir`, `/cancelar` | Recibir los avisos en ese chat o dejar de recibirlos. Cualquiera puede suscribirse; el chat de `TELEGRAM_CHAT_ID` los recibe siempre. Solo se guarda el id del chat, y se borra al cancelar |
| `/ayuda` | Qué puede hacer el bot |

El bot avisa cuando una provincia **pasa** a riesgo alto de brote y, con un mensaje más suave, cuando sube de bajo a medio (no repite mientras siga igual, y la primera semana que recibe de cada provincia solo le sirve de referencia). Los mensajes los redacta Qwen en lenguaje simple, con fechas en vez de números de semana y sin detalles internos del modelo; las razones salen de frases fijas y cada cifra se verifica contra los datos. Usa *long polling*, así que no necesita una URL pública. El token vive solo en `.env`, que no se sube a git.

## 10. Integración continua

GitHub Actions (`.github/workflows/ci.yml`) compila y prueba `kadi-core` y la API, construye la imagen Docker de la API, valida el `docker-compose.yml` y revisa la sintaxis de la ingesta en cada push y pull request.

## Estructura

```
kadi-ec/
├── docker-compose.yml     # clúster completo
├── docker-compose.gpu.yml # opcional: GPU NVIDIA para Ollama
├── .env.example           # memoria por máquina
├── infra/                 # configuración de Hadoop, Kafka y Spark; scripts de inicialización y carga
├── ingestion/             # scripts de ingesta (Python)
├── scripts/               # ingesta, batch, modelo, servicio y streaming con un solo comando
├── kadi-core/             # Java 17: common, batch, ml, producers, streaming y serving
├── kadi-api/              # Java 17: API Spring Boot WebFlux (hexagonal), Ollama, Telegram y boletín PDF
├── .github/workflows/     # integración continua
└── docs/                  # logo e isotipo, y figuras del informe
```
