<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/brand/kadi-logo-blanco.svg">
    <img src="docs/brand/kadi-logo-negro.svg" alt="KADI" width="320">
  </picture>
</p>

# KADI

KADI predice brotes de dengue y leptospirosis en Ecuador con 2 a 4 semanas de anticipación. Cruza los casos que publica el MSP con la lluvia, el clima, la población y el agua estancada que ve el radar de Sentinel-1, y ordena las 24 provincias según cuáles conviene atender primero.

Está hecho con HDFS, Kafka, Spark (batch, Structured Streaming y MLlib) y una API en Spring Boot.

Es el proyecto final de Procesamiento Masivo de Datos (UEES), de Karel Lázaro González Ruiz y Juan Diego Sotomayor Jiménez.

## Requisitos

- Git
- Docker Desktop con unos 8 GB de RAM (en Windows, sobre WSL 2)
- Python 3.10 o superior. En Windows usa el de python.org; el de MSYS2 no sirve.
- JDK 17 o superior
- Unos 3 GB de disco para los datos

Si tu PC tiene poca memoria, al final de `.env.example` hay una configuración ligera.

## Levantar el clúster

```bash
git clone https://github.com/karelgonzalezruiz/kadi-ec.git
cd kadi-ec
cp .env.example .env
docker compose up -d
```

La primera vez descarga unos 3 GB de imágenes. Al arrancar se crean solas las carpetas de HDFS (`/raw`, `/processed` y `/models`) y los tópicos de Kafka.

| Servicio | Dirección |
|---|---|
| HDFS | http://localhost:9870 |
| Spark | http://localhost:8080 |
| Historial de Spark | http://localhost:18080 |
| Kafka UI | http://localhost:8090 |
| MLflow | http://localhost:5000 |
| Web (landing y dashboard) | http://localhost:8082 |
| API | http://localhost:8081 |
| Kafka | `localhost:9094` |
| PostgreSQL | `localhost:5432`, usuario y clave `kadi` |

Para apagarlo, `docker compose down`. Con `-v` también se borran los datos.

## Cargar los datos y entrenar

Los scripts se corren en este orden:

```bash
bash scripts/ingesta.sh     # descarga los datos y los copia a HDFS
bash scripts/batch.sh       # limpia, integra y calcula las variables
bash scripts/modelo.sh      # entrena y compara los modelos
bash scripts/servicio.sh    # publica los resultados en PostgreSQL y levanta la API
```

En Windows hay un `.ps1` para cada uno:

```powershell
powershell -ExecutionPolicy Bypass -File scripts\ingesta.ps1
```

La ingesta tarda alrededor de una hora, casi todo en bajar y leer los PDF del MSP. El batch toma unos 3 minutos y el entrenamiento, unos 25.

Opciones de la ingesta:

| Bash | PowerShell | Qué hace |
|---|---|---|
| `--con-earthengine` | `-ConEarthEngine` | También baja la lluvia y el agua estancada |
| `--sin-descarga-msp` | `-SinDescargaMsp` | Usa los PDF que ya están descargados |
| `--sin-hdfs` | `-SinHdfs` | No copia nada a HDFS |

### Earth Engine

El histórico de lluvia (CHIRPS) y el agua estancada (Sentinel-1) salen de Google Earth Engine, que pide una cuenta. Las últimas semanas de lluvia se bajan de UCSB, sin cuenta. Usamos el proyecto `kadi-sentinel`; para usar otro, cambia la variable `GEE_PROJECT`.

```bash
.venv/Scripts/earthengine authenticate                      # en macOS y Linux: .venv/bin/
.venv/Scripts/python -m ingestion.satelite.verificar_gee    # prueba la conexión
```

El inicio de sesión usa el puerto 8085, así que tiene que estar libre.

Sin Earth Engine el batch funciona igual: toma la lluvia de Open-Meteo y deja vacía el agua estancada.

### Fecha de corte

Descargamos las gacetas del MSP el 9 de diciembre de 2026. Son datos preliminares y el MSP los corrige con el tiempo, de modo que una descarga posterior puede dar números distintos.

| Datos | Hasta |
|---|---|
| Dengue | 5 de diciembre de 2026 (semana 48) |
| Leptospirosis | 28 de noviembre de 2026 (semana 47) |
| Agua estancada (Sentinel-1) | 5 de diciembre de 2026 (semana 48) |
| Temperatura y humedad (Open-Meteo) | 2 de diciembre de 2026 |
| Lluvia (CHIRPS) | 5 de diciembre de 2026 (semana 48) |

CHIRPS tarda más de un mes en publicar la versión definitiva. Hasta el 31 de octubre la tomamos de Earth Engine; desde ahí usamos los archivos preliminares de UCSB.

## Cómo funciona

### Batch

Spark lee `/raw` y escribe Parquet en `/processed`, particionado por año y semana epidemiológica:

| Carpeta | Contenido |
|---|---|
| `casos_semanales` | Casos por enfermedad, provincia y semana |
| `ambiente_semanal` | Temperatura, humedad, lluvia y agua estancada |
| `canal_endemico` | Umbral de brote de cada provincia y semana |
| `features` | Variables del modelo |
| `predicciones` | Probabilidad, nivel y ranking (los escribe el entrenamiento) |
| `validacion_opendengue` | Comparación de nuestros totales con OpenDengue |

Hay brote cuando los casos de la semana superan la media histórica más dos desviaciones estándar. Pedimos además un mínimo de 2 casos, porque en provincias donde casi nunca hay, uno solo ya pasaría el umbral.

### Modelo

Para cada enfermedad y cada plazo (2, 3 y 4 semanas) comparamos regresión logística, Random Forest, GBT y un ensamble de los tres contra una línea base. Los hiperparámetros se eligen validando año por año de 2022 a 2024, y la prueba final es con 2025 y 2026. Nunca mezclamos semanas al azar, porque el modelo vería el futuro.

Damos prioridad al recall: no ver un brote sale más caro que enviar una brigada de más. Por eso el riesgo medio empieza en 15 % y el alto, en 50 %.

El modelo que hace los pronósticos se entrena al final con todas las semanas. Los modelos y sus métricas quedan en `/models`, y cada corrida se registra en MLflow.

### Streaming

Hacen falta dos terminales:

```bash
bash scripts/streaming.sh                                                           # escucha Kafka
bash scripts/streaming.sh --reproducir --desde 2026-30 --hasta 2026-48 --segundos 5  # envía el histórico
```

En PowerShell las opciones son `-Reproducir`, `-Desde`, `-Hasta` y `-Segundos`.

El reproductor publica una semana cada pocos segundos en `casos-reportados`, `clima` y `satelite-agua`. Spark aplica los modelos y manda a `alertas-riesgo` el riesgo de cada provincia. Los mensajes con errores, o de una semana que aún no pasó por el batch, van a `ingesta-errores` con el motivo.

## API

| Ruta | Qué devuelve |
|---|---|
| `GET /api/estado` | Última semana con datos y total de alertas |
| `GET /api/provincias` | Mapa de las provincias en GeoJSON |
| `GET /api/semanas?enfermedad=` | Semanas con datos |
| `GET /api/riesgo?enfermedad=&horizonte=&anio=&semana=` | Riesgo y ranking de las 24 provincias |
| `GET /api/series?enfermedad=&provincia=&desde=&hasta=` | Casos, umbral, lluvia y agua por semana |
| `GET /api/resumen?enfermedad=` | Totales por año |
| `GET /api/metricas` y `GET /api/modelos` | Métricas y modelos ganadores |
| `GET /api/metricas/curvas?enfermedad=&horizonte=` | Curvas ROC y precisión-recall |
| `GET /api/explicacion?provincia=` | Cuánto pesa cada variable en el riesgo |
| `GET /api/explicacion/texto?provincia=` | Lo mismo, redactado |
| `GET /api/simulador?provincia=&factor_lluvia=&agua_pct=&delta_temperatura=&delta_humedad=` | Riesgo con otro clima |
| `GET /api/boletin?anio=&semana=` | Boletín semanal en PDF |
| `POST /api/chat` | Chat: `{"mensajes":[{"rol":"usuario","texto":"¿Qué provincia tiene más riesgo?"}]}` |
| `GET /api/alertas` | Historial de alertas |
| `GET /api/alertas/en-vivo` y `ws://localhost:8081/ws/alertas` | Alertas en vivo, por SSE o WebSocket |
| `GET /api/ingesta/errores` y `GET /api/ingesta/resumen` | Mensajes rechazados |

Si no se indica la semana, usa la última.

## Extras

### Ollama

Un modelo de lenguaje local redacta las explicaciones y el boletín, y responde el chat. Para activarlo, pon esto en `.env` y vuelve a correr `docker compose up -d`:

```
COMPOSE_PROFILES=completo,llm
```

Descarga 5,2 GB. Corre en el procesador, pero va lento; si tienes una GPU NVIDIA, en `.env.example` están las líneas para usarla. Sin Ollama, las explicaciones y el boletín salen de una plantilla y el chat no está disponible.

La API revisa que las cifras de cada texto existan en los datos antes de mostrarlo.

### Bot de Telegram

1. Crea un bot con [@BotFather](https://t.me/BotFather) y copia el token en `TELEGRAM_TOKEN`, dentro de `.env`.
2. Escríbele `/start`, busca el id del chat en `https://api.telegram.org/bot<token>/getUpdates` y cópialo en `TELEGRAM_CHAT_ID`.
3. Reinicia la API con `docker compose up -d api`.

| Comando | Qué hace |
|---|---|
| `/riesgo` | Las 5 provincias con más riesgo de cada enfermedad (`/riesgo d` o `/riesgo l` para una sola) |
| `/explica Guayas` | Por qué una provincia tiene ese riesgo |
| `/alertas` | Provincias en riesgo alto |
| `/suscribir` y `/cancelar` | Activa o desactiva los avisos |
| `/ayuda` | Lista de comandos |

El bot avisa cuando una provincia sube a riesgo medio o alto, y no repite el aviso mientras siga igual.

El pronóstico es a 3 semanas. Si el MSP todavía no publica la última gaceta de una de las dos enfermedades, esa usa el de 4 semanas, para que la API, el bot, el chat y el boletín muestren las dos para la misma semana. Si se pide `horizonte` en la API, se respeta.

## Estructura

```
kadi-ec/
├── docker-compose.yml       # el clúster
├── docker-compose.gpu.yml   # GPU NVIDIA para Ollama (opcional)
├── infra/                   # configuración de Hadoop, Kafka y Spark
├── ingestion/               # descarga y lectura de datos (Python)
├── scripts/                 # un script por etapa
├── kadi-core/               # batch, modelos, productores y streaming (Java)
├── kadi-api/                # API, bot de Telegram y boletín (Java)
├── kadi-web/                # landing y dashboard (React, Vite y nginx)
├── informe/                 # figuras del informe
└── docs/                    # logo y figuras
```

GitHub Actions compila y prueba todo en cada push.
