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

## Encender y apagar

Solo hacen falta Git y Docker Desktop con unos 8 GB de RAM (en Windows, sobre WSL 2). Java, Python y Spark van dentro de los contenedores.

```bash
git clone https://github.com/karelgonzalezruiz/kadi-ec.git
cd kadi-ec
```

| | Windows | macOS y Linux |
|---|---|---|
| Encender | `.\kadi encender` | `bash kadi.sh encender` |
| Apagar | `.\kadi apagar` | `bash kadi.sh apagar` |
| Ver cómo va | `.\kadi estado` | `bash kadi.sh estado` |

Los comandos se corren en la carpeta del proyecto (`kadi-ec`). En Windows también sirve el doble clic en `kadi.cmd`, que abre un menú para encender, apagar y ver el estado.

Encender abre Docker si está cerrado, crea el `.env` la primera vez y levanta todo, incluido el streaming. La web queda en http://localhost:8082 en unos 15 segundos y el streaming, en menos de un minuto. Al apagar no se borra nada.

Si no usas estos comandos, `docker compose up -d` y `docker compose stop` hacen lo mismo.

### La primera vez

La primera vez no hay datos ni modelos, así que KADI los prepara solo, en este orden:

| Etapa | Tiempo aproximado |
|---|---|
| Descargar las imágenes de Docker y construir las de KADI | 10 min |
| Descargar y leer las gacetas del MSP, el clima y la población | 1 hora |
| Limpiar e integrar los datos con Spark | 3 min |
| Entrenar los modelos | 25 min |
| Publicar los resultados y encender el streaming | 2 min |

Mientras tanto la landing abre con los últimos datos guardados y el dashboard avisa que se están preparando. `kadi estado` dice en qué etapa va. Si se interrumpe, al encender de nuevo sigue desde la etapa que faltaba.

Los datos ocupan unos 800 MB. Si tu PC tiene poca memoria, al final de `.env.example` hay una configuración ligera.

### Otros comandos

| Comando | Qué hace |
|---|---|
| `kadi actualizar` | Baja los datos nuevos, reentrena y publica. La web sigue funcionando mientras tanto |
| `kadi reproducir 2026-30 2026-48 5` | Envía esas semanas por Kafka, una cada 5 segundos, para ver el streaming en vivo |
| `kadi registro` | Muestra lo que va haciendo el motor |
| `kadi construir` | Reconstruye las imágenes después de cambiar el código |

En esta tabla y en el resto del documento, `kadi` es `.\kadi` en Windows y `bash kadi.sh` en macOS y Linux.

### Si cambias el código

Docker usa una copia ya construida del código, así que un cambio no se ve hasta reconstruirla:

| Qué cambias | Qué corres |
|---|---|
| La web, la API o el streaming | `kadi construir` |
| El modelo, las variables o el batch | `kadi construir` y después `kadi actualizar`, para volver a entrenar |
| La memoria, las claves u otro valor de `.env` | `kadi encender` |

Si el cambio no compila, `kadi construir` se detiene y muestra el error; lo que estaba funcionando sigue igual. `kadi actualizar` también baja los datos nuevos del MSP, así que puede mover la fecha de corte y las métricas.

Los comandos dependen de `kadi.cmd`, `kadi.sh`, `scripts/`, `infra/`, `docker-compose.yml` y de los nombres de los servicios: si mueves o renombras algo de eso, hay que ajustarlos.

### Cómo funciona el encendido

`kadi` le da las órdenes a Docker Compose. Entre los contenedores hay uno, `motor`, que al arrancar revisa qué falta (datos, variables, modelos, resultados publicados), hace solo eso y deja el streaming encendido. Su código está en `infra/motor/motor.py`.

### Direcciones

| Servicio | Dirección |
|---|---|
| Web (landing y dashboard) | http://localhost:8082 |
| API | http://localhost:8081 |
| HDFS | http://localhost:9870 |
| Spark | http://localhost:8080 |
| Job de streaming | http://localhost:4040 |
| Historial de Spark | http://localhost:18080 |
| Kafka UI | http://localhost:8090 |
| MLflow | http://localhost:5000 (o el puerto de `MLFLOW_PUERTO` en `.env`) |
| Kafka | `localhost:9094` |
| PostgreSQL | `localhost:5432`, usuario y clave `kadi` |

## Datos

### Earth Engine

El histórico de lluvia (CHIRPS) y el agua estancada (Sentinel-1) salen de Google Earth Engine, que pide una cuenta. Es opcional: sin ella, la lluvia se toma de Open-Meteo y el agua estancada queda vacía.

Para usarla, inicia sesión una vez en tu PC (con Python instalado) y enciende KADI, que encuentra la sesión sola:

```bash
pip install earthengine-api
earthengine authenticate
```

Usamos el proyecto `kadi-sentinel`; para usar otro, cambia `GEE_PROJECT` en `.env`. Las últimas semanas de lluvia se bajan de UCSB.

### Fecha de corte

Descargamos las gacetas del MSP el 9 de diciembre de 2026, y la de leptospirosis de la semana 48, el 12 de diciembre. Son datos preliminares y el MSP los corrige con el tiempo, de modo que una descarga posterior puede dar números distintos.

| Datos | Hasta |
|---|---|
| Dengue | 5 de diciembre de 2026 (semana 48) |
| Leptospirosis | 5 de diciembre de 2026 (semana 48) |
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

Se enciende con todo lo demás y queda escuchando `casos-reportados`, `clima` y `satelite-agua`. Spark aplica los modelos y manda a `alertas-riesgo` el riesgo de cada provincia. Los mensajes con errores, o de una semana que aún no pasó por el batch, van a `ingesta-errores` con el motivo.

Guarda hasta dónde leyó: lo que llegue con KADI apagado se procesa al encenderlo. Si hay semanas publicadas que todavía no pasaron por el streaming, las envía al arrancar.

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
| `GET /api/modelos/pesos?enfermedad=&horizonte=` | Cuánto pesa cada variable en el pronóstico |
| `GET /api/metricas/curvas?enfermedad=&horizonte=` | Curvas ROC y precisión-recall |
| `GET /api/explicacion?provincia=` | Cuánto pesa cada variable en el riesgo |
| `GET /api/explicacion/texto?provincia=` | Lo mismo, redactado |
| `GET /api/simulador?enfermedad=&provincia=&factor_lluvia=&agua_pct=&delta_temperatura=&delta_humedad=` | Riesgo con otro clima |
| `GET /api/boletin?anio=&semana=` | Boletín semanal en PDF |
| `POST /api/chat` | Chat: `{"mensajes":[{"rol":"usuario","texto":"¿Qué provincia tiene más riesgo?"}],"contexto":{"enfermedad":"leptospirosis","provincia":"13"}}`. El `contexto` es opcional: si la pregunta no dice la enfermedad, se usa la de las preguntas anteriores, la del contexto o, si no hay ninguna, las dos |
| `GET /api/alertas` | Historial de alertas |
| `GET /api/alertas/en-vivo` y `ws://localhost:8081/ws/alertas` | Alertas en vivo, por SSE o WebSocket |
| `GET /api/ingesta/errores` y `GET /api/ingesta/resumen` | Mensajes rechazados |

Si no se indica la semana, usa la última.

## Extras

### Ollama

Un modelo de lenguaje local redacta las explicaciones y el boletín, y responde el chat. Si tu PC tiene una GPU NVIDIA, `kadi encender` lo activa al crear el `.env`. Para activarlo a mano, pon esto en `.env` y vuelve a encender:

```
COMPOSE_PROFILES=completo,llm
```

Descarga 5,2 GB. También corre en el procesador, pero va lento. Sin Ollama, las explicaciones y el boletín salen de una plantilla y el chat no está disponible.

La API revisa que las cifras de cada texto existan en los datos antes de mostrarlo.

### Bot de Telegram

1. Crea un bot con [@BotFather](https://t.me/BotFather) y copia el token en `TELEGRAM_TOKEN`, dentro de `.env`.
2. Escríbele `/start`, busca el id del chat en `https://api.telegram.org/bot<token>/getUpdates` y cópialo en `TELEGRAM_CHAT_ID`.
3. Vuelve a encender KADI.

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
├── kadi.cmd, kadi.sh        # encender, apagar y lo demás
├── infra/                   # motor y configuración de Hadoop, Kafka y Spark
├── ingestion/               # descarga y lectura de datos (Python)
├── kadi-core/               # batch, modelos, productores y streaming (Java)
├── kadi-api/                # API, bot de Telegram y boletín (Java)
├── kadi-web/                # landing y dashboard (React, Vite y nginx)
├── informe/                 # código de las figuras del informe
├── scripts/                 # lo que ejecuta kadi.cmd
└── docs/                    # logos y figuras
```

GitHub Actions compila y prueba todo en cada push.
