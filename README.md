# KADI — Alerta temprana de brotes de dengue y leptospirosis en Ecuador

Sistema de procesamiento masivo de datos que **predice el riesgo de brote de dengue y de
leptospirosis en las 24 provincias del Ecuador con 2, 3 y 4 semanas de anticipación**, y las
ordena en un **ranking de intervención** para que el MSP y los GAD sepan a dónde enviar
fumigación, brigadas y campañas antes de que los casos se disparen.

Cruza los casos semanales que publica el Ministerio de Salud Pública (MSP) en sus gacetas PDF
con la lluvia satelital (CHIRPS), la temperatura y la humedad (Open-Meteo, ERA5), el agua
estancada que ve el radar de **Sentinel-1** y la población del INEC. Todo corre sobre
**HDFS, Kafka y Spark** (batch, Structured Streaming y MLlib), con una API reactiva en
Spring Boot, un dashboard web, un chat con un modelo de lenguaje local y un bot de Telegram.

**Proyecto final — Procesamiento Masivo de Datos — Universidad de Especialidades Espíritu Santo (UEES).**
Karel Lázaro González Ruiz y Juan Diego Sotomayor Jiménez.

`24 provincias` · `2 enfermedades` · `3 horizontes` · `692 gacetas del MSP` · `17 376 registros semanales` · `5 tópicos de Kafka` · `6 modelos en producción` · `116 pruebas automáticas`

> Modelo académico. Los casos del MSP son **preliminares** y el Ministerio los corrige con el
> tiempo, así que una descarga posterior puede dar cifras distintas (ver
> [Fecha de corte](#fecha-de-corte)). KADI no reemplaza la vigilancia epidemiológica oficial:
> es una herramienta para decidir **dónde mirar primero**. Una probabilidad alta significa que
> la provincia se parece a las que en el pasado entraron en brote dentro de ese plazo, no que
> el brote sea seguro.

---

## Contenido

- [El problema](#el-problema)
- [KADI de punta a punta](#kadi-de-punta-a-punta)
- [Glosario](#glosario)
- [Encender, apagar y demás comandos](#encender-apagar-y-demás-comandos)
- [Direcciones y enlaces](#direcciones-y-enlaces)
- [El motor: cómo KADI se prepara solo](#el-motor-cómo-kadi-se-prepara-solo)
- [Datos y fecha de corte](#datos-y-fecha-de-corte)
- [Almacenamiento en HDFS](#almacenamiento-en-hdfs)
- [Batch en Spark](#batch-en-spark)
- [El modelo predictivo](#el-modelo-predictivo)
- [Resultados verificados](#resultados-verificados)
- [Kafka y el streaming](#kafka-y-el-streaming)
- [La API](#la-api)
- [La web: landing y dashboard](#la-web-landing-y-dashboard)
- [El chat analista](#el-chat-analista)
- [El bot de Telegram](#el-bot-de-telegram)
- [Explicaciones redactadas y boletín PDF](#explicaciones-redactadas-y-boletín-pdf)
- [Nuestro logo](#nuestro-logo)
- [Tecnologías utilizadas](#tecnologías-utilizadas)
- [Estructura del proyecto](#estructura-del-proyecto)
- [Pruebas e integración continua](#pruebas-e-integración-continua)
- [Alcance y limitaciones](#alcance-y-limitaciones)
- [Integrantes](#integrantes)
- [Licencia](#licencia)

---

## El problema

Después de El Niño, el agua estancada, el calor y la humedad favorecen la reproducción del
mosquito *Aedes aegypti*, que transmite el **dengue**, y la propagación de la
**leptospirosis**, que se contagia por contacto con agua o suelo contaminados con orina de
animales infectados. Los brotes suelen aparecer entre 2 y 6 semanas después de las lluvias
intensas. Ese retraso es justamente la ventana que KADI aprovecha: si el riesgo se ve venir
con 2 a 4 semanas de anticipación, hay tiempo para fumigar, abastecer los centros de salud y
avisar a la población.

La unidad de análisis es **provincia × semana epidemiológica**. Para cada combinación KADI
responde una pregunta concreta: *¿cuál es la probabilidad de que esta provincia esté en brote
dentro de 2, 3 o 4 semanas?*

---

## KADI de punta a punta

El dato recorre cinco fases, siempre en el mismo orden: **ingesta → batch → modelo →
streaming → servicio**.

```mermaid
flowchart LR
    subgraph Fuentes
        MSP[Gacetas PDF del MSP]
        CH[CHIRPS<br/>lluvia]
        OM[Open-Meteo ERA5<br/>temperatura y humedad]
        S1[Sentinel-1<br/>agua estancada]
        INEC[HDX e INEC<br/>límites y población]
    end
    subgraph Ingesta["1. Ingesta en Python"]
        PY[pdfplumber, Earth Engine,<br/>descargas HTTP]
    end
    subgraph HDFS["HDFS: NameNode y 3 DataNodes, replicación 3"]
        RAW["/raw"]
        PROC["/processed<br/>Parquet por año y semana"]
        MOD["/models"]
    end
    subgraph Spark["Spark: máster y 2 workers"]
        B[2. Batch<br/>limpieza y variables]
        ML[3. MLlib<br/>entrenamiento]
        ST[4. Structured Streaming]
        SV[Publicación<br/>a PostgreSQL]
    end
    subgraph Kafka["Kafka: 1 broker KRaft, 3 particiones por tópico"]
        T1[casos-reportados]
        T2[clima]
        T3[satelite-agua]
        T4[alertas-riesgo]
        T5[ingesta-errores]
    end
    P[Productores replay]
    MLF[MLflow<br/>registro de entrenamientos]
    PG[(PostgreSQL + PostGIS)]
    API[5. API Spring WebFlux]
    WEB[Landing y dashboard]
    TG[Bot de Telegram]
    LLM[Ollama<br/>modelo de lenguaje local]

    MSP & CH & OM & S1 & INEC --> PY --> RAW
    RAW --> B --> PROC
    PROC --> ML --> MOD
    ML -.-> MLF
    PROC --> P --> T1 & T2 & T3
    T1 & T2 & T3 --> ST
    PROC & MOD --> ST
    ST --> T4 & T5
    PROC & MOD --> SV --> PG
    PG --> API
    T4 & T5 --> API
    API --> WEB
    API --> TG
    API <--> LLM
```

| Fase | Qué hace | Dónde está |
|---|---|---|
| **1. Ingesta** | Descarga y lee las 692 gacetas del MSP, la lluvia, el clima, el radar y la población, y deja todo crudo en `/raw`. | `ingestion/` (Python) |
| **2. Batch** | Spark limpia, une las cinco fuentes en una tabla provincia × semana desde 2020, calcula el canal endémico y las variables del modelo, y las guarda en Parquet. | `kadi-core/kadi-batch` |
| **3. Modelo** | Spark MLlib compara cuatro modelos y una línea base para cada enfermedad y horizonte, elige el que mejor anticipa los brotes y guarda modelos y métricas en `/models`. | `kadi-core/kadi-ml` |
| **4. Streaming** | Los productores reproducen las semanas por Kafka; Spark Structured Streaming recalcula el riesgo con cada dato y publica una alerta por provincia en `alertas-riesgo`. | `kadi-core/kadi-producers`, `kadi-core/kadi-streaming` |
| **5. Servicio** | Spark publica los resultados en PostgreSQL/PostGIS; la API los sirve al dashboard, recibe las alertas en vivo, alimenta el bot de Telegram y conversa con el modelo de lenguaje. | `kadi-core/kadi-serving`, `kadi-api`, `kadi-web` |

---

## Glosario

| Término | Qué significa en KADI |
|---|---|
| **Semana epidemiológica (SE)** | Semana de domingo a sábado que usa el MSP para contar casos. La semana 1 es la que contiene el primer miércoles del año. |
| **Canal endémico** | Lo "normal" para una provincia en esa semana del año: la media histórica de casos de 2020 a 2024 en la semana anterior, la misma y la siguiente, **más dos desviaciones estándar**. |
| **Umbral** | El valor del canal endémico para una provincia y semana. Es la línea amarilla punteada de los gráficos. |
| **Brote** | Semana en la que los casos **superan el umbral** y además son **al menos 2**. El mínimo evita que, en provincias donde casi nunca hay casos, uno solo cuente como brote. |
| **Horizonte** | Cuántas semanas adelante mira el pronóstico: 2, 3 o 4. El que se muestra por defecto es el de 3. |
| **Probabilidad de brote** | Lo que devuelve el modelo, ya calibrado: de 0 % a 100 %. |
| **Nivel de riesgo** | Bajo (menos de 15 %), medio (de 15 % a 50 %) y alto (50 % o más). |
| **Ranking** | Las 24 provincias ordenadas de mayor a menor probabilidad: el orden en que conviene intervenir. |
| **Rezago (*lag*)** | El valor de una variable una, dos, tres o cuatro semanas antes. La lluvia de hace tres semanas pesa más que la de hoy, porque el mosquito necesita tiempo para crecer. |
| **Recall** | De los brotes que ocurrieron, qué parte avisó el modelo. En salud pública es la métrica principal. |
| **Precisión** | De los avisos que dio el modelo, qué parte terminó en brote. |
| **AUC ROC y AUC PR** | Qué tan bien separa el modelo las semanas con brote de las semanas sin brote, sin depender de un umbral. La PR es más exigente cuando los brotes son pocos. |
| **Persistencia** | La línea base: "si hoy hay brote, dentro de *h* semanas también". Un modelo útil tiene que ganarle. |
| **Replay** | Reproducir por Kafka semanas ya publicadas, como si llegaran en tiempo real. |
| **DLQ** | *Dead letter queue*: el tópico `ingesta-errores`, donde va cada mensaje rechazado con su motivo. |

---

## Encender, apagar y demás comandos

Solo hacen falta **Git** y **Docker Desktop** con unos 8 GB de RAM asignados (en Windows,
sobre WSL 2). Java, Python, Spark, Kafka y Hadoop van dentro de los contenedores.

```bash
git clone https://github.com/karelgonzalezruiz/kadi-ec.git
cd kadi-ec
```

Todos los comandos se corren en la carpeta del proyecto (`kadi-ec`). En Windows se escribe
`.\kadi` y en macOS, Linux o Git Bash, `bash kadi.sh`. En Windows también sirve el doble clic
en `kadi.cmd`, que abre un menú para encender, apagar y ver el estado.

| Comando (Windows) | Comando (macOS y Linux) | Qué hace |
|---|---|---|
| `.\kadi encender` | `bash kadi.sh encender` | Abre Docker si está cerrado, crea el `.env` la primera vez y levanta todo, streaming incluido. Si la PC tiene una GPU NVIDIA, activa Ollama. |
| `.\kadi apagar` | `bash kadi.sh apagar` | Detiene los contenedores sin borrar nada: datos, modelos, alertas y suscriptores quedan guardados. |
| `.\kadi estado` | `bash kadi.sh estado` | Dice en qué etapa va el motor y qué contenedores están arriba. |
| `.\kadi actualizar` | `bash kadi.sh actualizar` | Baja las gacetas y el clima nuevos, vuelve a calcular las variables, reentrena y publica. La web sigue funcionando mientras tanto. |
| `.\kadi reproducir 2026-30 2026-48 5` | `bash kadi.sh reproducir 2026-30 2026-48 5` | Envía por Kafka las semanas 30 a 48 de 2026, una cada 5 segundos, para ver el streaming en vivo. |
| `.\kadi registro` | `bash kadi.sh registro` | Muestra en vivo lo que va haciendo el motor (las últimas 80 líneas y lo que sigue). |
| `.\kadi construir` | `bash kadi.sh construir` | Reconstruye las imágenes de KADI después de cambiar el código. Si algo no compila, se detiene y lo que estaba funcionando sigue igual. |

Sin estos comandos, `docker compose up -d` y `docker compose stop` hacen lo mismo que
encender y apagar.

> **Antes de `reproducir` o `actualizar` con el bot encendido**: cada semana que pasa por el
> streaming puede generar avisos reales a los chats suscritos. `actualizar` además puede mover
> la fecha de corte y las métricas, porque baja datos nuevos del MSP.

### La primera vez

La primera vez no hay datos ni modelos, así que KADI los prepara solo, en este orden:

| Etapa | Tiempo aproximado |
|---|---|
| Descargar las imágenes de Docker y construir las de KADI | 10 min |
| Descargar y leer las gacetas del MSP, el clima y la población | 1 hora |
| Limpiar e integrar los datos con Spark | 3 min |
| Entrenar los modelos | 25 min |
| Publicar los resultados y encender el streaming | 2 min |

Mientras tanto la landing abre con los últimos datos guardados y el dashboard avisa que se
están preparando. Si se interrumpe, al encender de nuevo sigue desde la etapa que faltaba. Los
datos ocupan unos 800 MB.

### Configuración (`.env`)

`kadi encender` crea `.env` a partir de `.env.example` la primera vez. Estos son los valores
que más se tocan:

| Variable | Para qué sirve |
|---|---|
| `SPARK_WORKERS`, `SPARK_WORKER_CORES`, `SPARK_WORKER_MEMORY` | Tamaño del clúster de Spark (por defecto, 2 workers de 4 núcleos y 3 GB). |
| `NAMENODE_HEAP`, `DATANODE_HEAP`, `KAFKA_HEAP` | Memoria de HDFS y Kafka. Al final de `.env.example` hay un **perfil ligero** para PC de 12 GB. |
| `POSTGRES_USER`, `POSTGRES_PASSWORD` | Usuario y clave de PostgreSQL (`kadi` / `kadi`). |
| `GEE_PROJECT`, `EARTHENGINE_DIR` | Proyecto y sesión de Google Earth Engine (opcional). |
| `MLFLOW_PUERTO` | Puerto de MLflow. Windows a veces reserva el 5000; en ese caso, usa otro, por ejemplo 5025. |
| `COMPOSE_PROFILES` | `completo` levanta MLflow; `completo,llm` agrega Ollama. |
| `OLLAMA_MODELO` | Modelo de lenguaje: `qwen3.5:4b-q8_0` (Qwen 3.5 de 4B en 8 bits, 5,2 GB). |
| `TELEGRAM_TOKEN`, `TELEGRAM_CHAT_ID` | Token del bot y chat de vigilancia. Vacíos, el bot queda apagado y KADI funciona igual. |

### Si cambias el código

Docker usa una copia ya construida del código, así que un cambio no se ve hasta reconstruirla:

| Qué cambias | Qué corres |
|---|---|
| La web, la API o el streaming | `kadi construir` |
| El modelo, las variables o el batch | `kadi construir` y después `kadi actualizar`, para volver a entrenar |
| La memoria, las claves u otro valor de `.env` | `kadi encender` |

Los comandos dependen de `kadi.cmd`, `kadi.sh`, `scripts/`, `infra/`, `docker-compose.yml` y
de los nombres de los servicios: si mueves o renombras algo de eso, hay que ajustarlos.

---

## Direcciones y enlaces

| Servicio | Dirección | Para qué |
|---|---|---|
| Web (landing y dashboard) | http://localhost:8082 | La interfaz de KADI. El dashboard está en http://localhost:8082/dashboard |
| API | http://localhost:8081 | Los datos en JSON, el boletín PDF y las alertas en vivo |
| HDFS | http://localhost:9870 | Explorar `/raw`, `/processed` y `/models` |
| Spark | http://localhost:8080 | El máster y sus dos workers |
| Job de streaming | http://localhost:4040 | Los micro-lotes de Structured Streaming |
| Historial de Spark | http://localhost:18080 | Los jobs de batch y entrenamiento ya terminados |
| Kafka UI | http://localhost:8090 | Tópicos, particiones y mensajes |
| MLflow | http://localhost:5000 (o `MLFLOW_PUERTO`) | Corridas de entrenamiento con sus parámetros y métricas |
| Kafka | `localhost:9094` | Para conectar un cliente desde la PC |
| PostgreSQL | `localhost:5432` | Usuario y clave `kadi` |
| Ollama | `localhost:11434` (con el perfil `llm`) | El modelo de lenguaje local |
| Bot de Telegram | https://t.me/kadi_alertas_bot | Consultas y avisos en el teléfono |
| Repositorio | https://github.com/karelgonzalezruiz/kadi-ec | Código fuente |

---

## El motor: cómo KADI se prepara solo

`kadi` solo le da órdenes a Docker Compose. Quien decide qué hacer es el contenedor `motor`
(`infra/motor/motor.py`): al arrancar revisa qué falta, hace solo eso y deja el streaming
encendido. Cada etapa deja una **marca** en HDFS o en PostgreSQL, así que es idempotente:
encender dos veces no repite el trabajo.

| Etapa | Marca que indica que ya está hecha |
|---|---|
| Ingesta | `data/raw` completo y `/raw/calendario_semanas.csv` en HDFS |
| Batch | `/processed/validacion_opendengue/_SUCCESS` |
| Modelo | `/models/ajustes_csv` y `/processed/predicciones` |
| Servicio | Tablas `variables_semana` y `prediccion` con filas |
| Streaming | El job queda escuchando Kafka; su avance se guarda en un *checkpoint* en HDFS |

```mermaid
---
config:
  sequence:
    mirrorActors: false
---
sequenceDiagram
    actor Usuario
    participant K as kadi encender
    participant DC as Docker Compose
    participant M as motor
    participant H as HDFS
    participant S as Spark
    participant PG as PostgreSQL
    participant KF as Kafka
    Usuario->>K: kadi encender
    K->>DC: up -d (crea .env si falta)
    DC->>M: arranca después de HDFS, Kafka, Spark y PostgreSQL
    M->>H: ¿existen las marcas de cada etapa?
    alt falta la ingesta
        M->>M: descarga gacetas, clima, radar y población
        M->>H: copia data/raw a /raw
    end
    alt falta el batch o el modelo
        M->>S: spark-submit BatchApp y luego MlApp
        S->>H: Parquet en /processed y modelos en /models
    end
    alt falta publicar
        M->>S: spark-submit ServicioApp
        S->>PG: tablas provincia, semana_provincia, prediccion, metrica...
    end
    M->>S: spark-submit StreamingApp (queda corriendo)
    M->>PG: ¿hay semanas publicadas sin alertas?
    opt semanas pendientes
        M->>KF: las reproduce por Kafka
    end
    M-->>DC: healthcheck "Listo"
```

`kadi estado` lee ese avance desde `/tmp/kadi-estado`, el mismo archivo que usa el
*healthcheck* del contenedor. `kadi actualizar` vuelve a correr las etapas sin borrar lo
anterior hasta que lo nuevo está listo, por eso la web no se cae.

---

## Datos y fecha de corte

### Fuentes

| Fuente | Qué aporta | Cómo se obtiene |
|---|---|---|
| **Gacetas del MSP** | Casos de dengue (enfermedades transmitidas por vectores) y de leptospirosis (eventos zoonóticos) por provincia y semana | 692 PDF desde 2020, leídos con `pdfplumber` |
| **CHIRPS** | Lluvia diaria a 0,05° | Google Earth Engine hasta el 31 de octubre de 2026; desde ahí, archivos preliminares de UCSB |
| **Open-Meteo (ERA5)** | Temperatura y humedad diarias | API histórica en el centroide de cada provincia |
| **Sentinel-1 (radar SAR)** | Porcentaje del área provincial con agua estancada | Google Earth Engine, polarización VH |
| **HDX y COD-PS del INEC** | Límites provinciales y población 2020 | GeoJSON de HDX y tablas de población |
| **OpenDengue** | Validación externa de los totales | CSV público (CC BY-SA) |

### Cómo se leen las gacetas

Las gacetas cambiaron de nombre y de formato con los años (`DENGUE-SE_14_2020_GACETA.pdf`,
`Enfermedades-Trasmitidas-por-Vectores-DNVE-SE-XX.pdf`, `ETV_Gaceta_XX.pdf`...). Cada formato
tiene su propio lector (patrón *Strategy* en `ingestion/msp/parsers.py`) y todos pasan la
misma prueba: **acumulado de la semana anterior + casos de la semana = total acumulado**. Si
una tabla no cuadra, se descarta y se usa la gaceta siguiente. Las gacetas publican casos
**acumulados**; Spark los convierte después en casos de cada semana.

### Cómo se mide el agua estancada

El radar de Sentinel-1 ve a través de las nubes, algo clave en la Costa y la Amazonía. El agua
quieta refleja la señal lejos del satélite, así que se ve oscura: un píxel cuenta como agua
cuando su retrodispersión VH es menor que **−20 dB**. Se quitan el agua permanente (ríos y
lagos que según el JRC tienen agua más del 80 % del tiempo) y las pendientes mayores de 5°,
donde el agua no se estanca. El resultado es el porcentaje del área de cada provincia con agua
estancada en esa semana.

### Earth Engine

CHIRPS y Sentinel-1 salen de Google Earth Engine, que pide una cuenta. Es opcional: sin ella, la
lluvia se toma de Open-Meteo y el agua estancada queda vacía. Para usarla, inicia sesión una vez
en tu PC (con Python instalado) y enciende KADI, que encuentra la sesión sola:

```bash
pip install earthengine-api
earthengine authenticate
```

Usamos el proyecto `kadi-sentinel`; para usar otro, cambia `GEE_PROJECT` en `.env`.

### Fecha de corte

Descargamos las gacetas del MSP el **9 de diciembre de 2026**, y la de leptospirosis de la
semana 48, el **12 de diciembre de 2026**.

| Datos | Hasta |
|---|---|
| Dengue | 5 de diciembre de 2026 (semana 48) |
| Leptospirosis | 5 de diciembre de 2026 (semana 48) |
| Agua estancada (Sentinel-1) | 5 de diciembre de 2026 (semana 48) |
| Temperatura y humedad (Open-Meteo) | 2 de diciembre de 2026 |
| Lluvia (CHIRPS) | 5 de diciembre de 2026 (semana 48) |

Para evaluar los clasificadores se hizo un corte por **semana de emisión del pronóstico**:
**2020–2024** para el entrenamiento (incluye El Niño 2023–24) y **2025–2026** para evaluar
los pronósticos y ajustar la calibración de las probabilidades.

---

## Almacenamiento en HDFS

HDFS corre con un NameNode y **tres DataNodes** (`datanode`, `datanode2` y `datanode3`), y cada
bloque se guarda tres veces (`dfs.replication=3`), una en cada DataNode. Si uno se apaga, los
archivos se siguen leyendo de las otras dos copias y, al volver, el NameNode completa la copia
que falte. Para comprobarlo:

```bash
docker compose exec namenode hdfs dfsadmin -report   # «Live datanodes (3)»
docker compose exec namenode hdfs fsck /             # «Average block replication: 3.0»
```

En la interfaz web, http://localhost:9870 → **Datanodes** muestra los tres nodos «In Service» y
**Utilities → Browse the file system** muestra la columna *Replication* en 3.

| Zona | Contenido |
|---|---|
| `/raw` | Lo descargado, tal cual: tablas de las gacetas, clima, lluvia, radar, población, límites y el calendario de semanas |
| `/processed` | Parquet particionado por `anio` y `semana` (ver la tabla siguiente) y los *checkpoints* del streaming |
| `/models` | Modelos ganadores por enfermedad y horizonte, la regresión logística de cada uno, umbrales, calibraciones y la tabla de métricas |

| Carpeta de `/processed` | Contenido |
|---|---|
| `casos_semanales` | Casos por enfermedad, provincia y semana |
| `ambiente_semanal` | Temperatura, humedad, lluvia y agua estancada |
| `canal_endemico` | Umbral de brote de cada provincia y semana del año |
| `features` | Las variables del modelo y las etiquetas de brote a 2, 3 y 4 semanas |
| `predicciones` | Probabilidad, nivel y ranking (los escribe el entrenamiento) |
| `validacion_opendengue` | Comparación de nuestros totales con OpenDengue |

---

## Batch en Spark

`BatchApp` (`kadi-core/kadi-batch`) corre cinco etapas, cada una con la misma estructura
(patrón *Template Method*: leer, transformar, validar, escribir):

1. **`casos_semanales`** — convierte los acumulados en casos de cada semana, interpola las
   semanas sin gaceta, respeta las revisiones del MSP (la gaceta más nueva manda) y ajusta la
   población a 2025 y 2026 para calcular la **tasa por 100 000 habitantes**.
2. **`ambiente_semanal`** — agrega por semana la lluvia (CHIRPS, o Open-Meteo reescalada si no
   hay CHIRPS), la temperatura, la humedad y el agua estancada.
3. **`canal_endemico`** — media + 2 desviaciones estándar de 2020–2024 para cada provincia y
   semana del año, usando la semana anterior, la misma y la siguiente para que no dependa de una
   sola observación.
4. **`features`** — arma las variables del modelo y las etiquetas `brote_h2`, `brote_h3` y
   `brote_h4` (si hubo brote 2, 3 o 4 semanas después).
5. **`validacion_opendengue`** — compara los totales anuales con OpenDengue para detectar
   errores de lectura.

### Variables del modelo

| Grupo | Variables |
|---|---|
| Casos recientes | Casos y su logaritmo, tasa por 100 mil, rezagos de 1 a 4 semanas, acumulado de 4 semanas, tendencia a 1 y 4 semanas, razón casos/umbral y su rezago |
| Brotes recientes | Si hay brote, si lo hubo la semana pasada y semanas desde el último brote |
| Lluvia | Lluvia de la semana, rezagos de 1 a 4 semanas, acumulados y anomalía frente a lo normal |
| Agua estancada | Porcentaje de Sentinel-1 y su rezago (solo si la imagen cubre al menos el 50 % de la provincia) |
| Clima | Temperatura y humedad medias, su rezago y su media de 4 semanas |
| Contexto | Densidad de población, región, casos por 100 mil de las provincias vecinas la semana anterior y la época del año (seno y coseno de la semana) |

Todas las variables mínimas del enunciado están: lluvia con rezagos de 1 a 4 semanas,
porcentaje de agua estancada, temperatura y humedad, casos de semanas anteriores y densidad
poblacional.

---

## El modelo predictivo

Para **cada enfermedad y cada horizonte** (2 × 3 = 6 problemas) `MlApp` (`kadi-core/kadi-ml`)
compara cinco candidatos con Spark MLlib:

| Candidato | Qué es |
|---|---|
| **Regresión logística** | Lineal, con regularización L2. Además de competir, se exporta siempre: con ella se explica cada pronóstico y funciona el simulador. |
| **Random Forest** | Muchos árboles de decisión entrenados con muestras distintas que votan. |
| **GBT** | Árboles que se entrenan uno tras otro, cada uno corrigiendo al anterior. |
| **Ensamble** | El promedio de los tres anteriores. |
| **Persistencia** | La línea base: "si hoy hay brote, dentro de *h* semanas también". |

```mermaid
flowchart LR
    F[features<br/>2020-2026] --> A[Ajuste de hiperparámetros<br/>walk-forward]
    A --> V1[Entrena 2020-2021<br/>valida 2022]
    A --> V2[Entrena 2020-2022<br/>valida 2023]
    A --> V3[Entrena 2020-2023<br/>valida 2024]
    V1 & V2 & V3 --> G[Gana el mayor AUC PR<br/>en validación]
    G --> P[Entrena los clasificadores con 2020-2024<br/>y pronostica para 2025-2026]
    P --> C[Calibración de Platt<br/>y niveles 15 % y 50 %]
    C --> PR[Modelo de producción<br/>reentrenado con todo]
    PR --> HD["/models y /processed/predicciones"]
    P --> MF[MLflow]
```

- **Validación temporal, nunca aleatoria.** Si se mezclan semanas al azar, el modelo vería el
  futuro (la semana 30 ayudaría a predecir la 29) y las métricas saldrían infladas.
- **Pipeline de cada modelo:** imputación por la mediana, codificación *one-hot* de la región,
  ensamblado de variables y el clasificador. Las semanas de brote, que son pocas, se ponderan
  más para que el modelo no aprenda a decir siempre "no hay brote".
- **Calibración de las probabilidades.** Durante el entrenamiento se da más peso a las semanas
  con brote para que el clasificador aprenda a detectarlas. Esa ponderación puede elevar los
  puntajes, así que después se aplica la calibración de Platt para que los porcentajes se
  acerquen a la frecuencia observada. Por ejemplo, si el modelo estima un 20 % de riesgo en
  varias situaciones parecidas, buscamos que aproximadamente 20 de cada 100 terminen en brote.
  El ajuste usa predicciones y brotes observados de **2025–2026**, después del periodo con el
  que se construyó el canal endémico (2020–2024). La transformación conserva el orden del
  ranking y las AUC, y el cambio de escala puede mover una provincia por encima o por debajo
  de los umbrales de **15 %** y **50 %**.
- **Niveles fijos:** medio desde 15 % y alto desde 50 %. Las métricas cuentan como aviso desde
  el riesgo medio.
- **Por qué el recall manda:** en salud pública, un brote sin aviso cuesta vidas y
  hospitalizaciones; una brigada de más cuesta combustible y horas de trabajo. Por eso KADI avisa
  desde un umbral bajo y acepta más falsas alarmas a cambio de dejar escapar menos brotes.
- **Anticipación real:** además de las métricas por semana, se cuentan los **episodios** de
  brote (rachas de semanas seguidas) y cuántos fueron avisados con al menos una semana de
  ventaja, dentro de una ventana de 6 semanas.
- **MLflow** registra cada corrida con sus hiperparámetros y métricas.

---

## Resultados verificados

Los hiperparámetros y el modelo ganador se eligieron por AUC PR en la validación temporal
anterior a 2025. Las AUC de **2025–2026** miden qué tan bien los clasificadores ordenaron las
semanas según el riesgo de brote. Las métricas al **15 %** y el número de episodios avisados
describen cómo habrían funcionado las alertas en ese histórico con la calibración ajustada
sobre el mismo periodo. A 3 semanas, en las dos enfermedades ganó la **regresión logística**.

### Dengue a 3 semanas

| Modelo | Recall | Precisión | F1 | F2 | AUC ROC | AUC PR | Episodios avisados |
|---|---:|---:|---:|---:|---:|---:|---:|
| **Regresión logística (en uso)** | **75,7 %** | **50,4 %** | **0,605** | **0,688** | **0,872** | **0,701** | 77 / 122 |
| Random Forest | 87,1 % | 38,9 % | 0,538 | 0,698 | 0,851 | 0,564 | 104 / 122 |
| GBT | 80,7 % | 36,2 % | 0,500 | 0,648 | 0,827 | 0,525 | 107 / 122 |
| Ensamble | 83,6 % | 41,7 % | 0,556 | 0,696 | 0,861 | 0,623 | 99 / 122 |
| Persistencia (línea base) | 62,9 % | 67,5 % | 0,651 | 0,637 | 0,778 | 0,585 | 54 / 122 |

### Leptospirosis a 3 semanas

| Modelo | Recall | Precisión | F1 | F2 | AUC ROC | AUC PR | Episodios avisados |
|---|---:|---:|---:|---:|---:|---:|---:|
| **Regresión logística (en uso)** | **56,0 %** | **30,6 %** | **0,396** | **0,480** | **0,812** | **0,388** | 132 / 180 |
| Random Forest | 79,8 % | 25,9 % | 0,391 | 0,563 | 0,765 | 0,238 | 159 / 180 |
| GBT | 62,0 % | 25,2 % | 0,358 | 0,480 | 0,736 | 0,238 | 161 / 180 |
| Ensamble | 69,7 % | 26,8 % | 0,387 | 0,528 | 0,783 | 0,268 | 154 / 180 |
| Persistencia (línea base) | 34,2 % | 34,2 % | 0,342 | 0,342 | 0,623 | 0,271 | 114 / 180 |

### Los tres horizontes del modelo en uso

| Enfermedad | Horizonte | Recall | F1 | AUC ROC | AUC PR |
|---|---:|---:|---:|---:|---:|
| Dengue | 2 semanas | 78,3 % | 0,650 | 0,899 | 0,751 |
| Dengue | 3 semanas | 75,7 % | 0,605 | 0,872 | 0,701 |
| Dengue | 4 semanas | 74,7 % | 0,590 | 0,856 | 0,662 |
| Leptospirosis | 2 semanas | 58,2 % | 0,415 | 0,825 | 0,419 |
| Leptospirosis | 3 semanas | 56,0 % | 0,396 | 0,812 | 0,388 |
| Leptospirosis | 4 semanas | 56,1 % | 0,398 | 0,807 | 0,376 |

Cómo leerlo:

- En dengue el modelo le gana a la persistencia en **recall (+12,8 puntos) y en AUC PR (0,701
  frente a 0,585)**: detecta brotes que todavía no habían empezado, que es justo lo que la
  persistencia no puede hacer.
- Random Forest y GBT avisan más episodios, pero con muchas más falsas alarmas (más del 40 % de
  las semanas en aviso). Se elige por AUC PR en validación, no por recall en prueba, para no
  ajustar la decisión a los años de prueba.
- Leptospirosis es más difícil: tiene muchos menos casos (906 en 2026 frente a 54 385 de
  dengue), así que un par de casos más o menos cambia si una semana es brote. Aun así el modelo
  supera a la persistencia en recall (56,0 % frente a 34,2 %), en AUC ROC (0,812 frente a 0,623)
  y en AUC PR (0,388 frente a 0,271).
- Lo que más pesa en el pronóstico son los **brotes y casos recientes** (semanas desde el último
  brote, si hay brote, la razón casos/umbral, las provincias vecinas). El clima mueve unos pocos
  puntos; en leptospirosis la temperatura y el agua estancada aparecen entre las diez variables
  con más peso. Se puede ver en `GET /api/modelos/pesos`.

Estas cifras son las de la API en la fecha de corte; `kadi actualizar` las recalcula.

---

## Kafka y el streaming

### Tópicos

Kafka 4.2 corre en modo **KRaft** (sin ZooKeeper). `kafka-init` crea los cinco tópicos al
arrancar, con **3 particiones** y retención ilimitada, para poder reproducir cualquier semana.

| Tópico | Quién escribe | Quién lee | Clave | Contenido |
|---|---|---|---|---|
| `casos-reportados` | Productor de casos | Streaming | Código de provincia | Casos de una enfermedad, provincia y semana |
| `clima` | Productor de clima | Streaming | Código de provincia | Lluvia, temperatura y humedad de la semana |
| `satelite-agua` | Productor de agua | Streaming | Código de provincia | Porcentaje de agua estancada de Sentinel-1 |
| `alertas-riesgo` | Streaming | API | Código de provincia | Probabilidad, nivel, ranking y factores que más pesan |
| `ingesta-errores` | Streaming | API | — | El mensaje rechazado, su tópico y el motivo |

Usar el código de provincia como clave hace que todos los mensajes de una provincia caigan en
la misma partición y se procesen en orden.

### Productores

`ReplayApp` (`kadi-core/kadi-producers`) reproduce el histórico como si llegara en tiempo real:
lee las semanas pedidas de `/processed` y las publica en orden, con una pausa entre semanas.
Cada tipo de dato tiene su productor (patrón *Template Method*: `Replayer` de clima, de agua y
de casos). Envían con `acks=all` e idempotencia activada, para que un reintento no duplique
mensajes.

### Qué pasa con un dato, de Kafka a la pantalla

Es el flujo que pide el enunciado: **dato en Kafka → Spark → alerta → dashboard**.

```mermaid
---
config:
  sequence:
    mirrorActors: false
---
sequenceDiagram
    participant R as ReplayApp
    participant K as Kafka
    participant S as StreamingApp (Spark)
    participant H as HDFS /models y /processed
    participant A as API (ConsumidorAlertas)
    participant PG as PostgreSQL
    participant W as Dashboard
    participant T as Bot de Telegram
    R->>K: casos-reportados, clima y satelite-agua (clave = provincia)
    loop cada 5 segundos (micro-lote)
        S->>K: lee los mensajes nuevos
        S->>S: valida rango y formato
        alt mensaje inválido o semana sin batch
            S->>K: ingesta-errores (mensaje + motivo)
            K->>A: ConsumidorErrores
            A->>PG: tabla ingesta_error
        else mensaje válido
            S->>H: toma la fila de variables de esa provincia y semana
            S->>S: reemplaza los valores con los que llegaron por Kafka
            S->>S: aplica el modelo elegido y su calibración
            S->>S: probabilidad, nivel y ranking de las 24 provincias
            S->>K: alertas-riesgo
        end
    end
    K->>A: alertas-riesgo
    A->>PG: guarda en la tabla alerta
    A-->>W: WebSocket /ws/alertas y SSE /api/alertas/en-vivo
    A->>T: si la provincia subió de nivel, avisa a los suscriptores
```

Detalles que importan:

- **Micro-lotes de 5 segundos** con `foreachBatch`: cada lote se procesa como un DataFrame de
  Spark y se reutiliza exactamente el mismo modelo del batch.
- **Checkpoint en HDFS:** el streaming guarda hasta dónde leyó. Lo que llegue con KADI apagado
  se procesa al encenderlo, sin repetir ni saltar mensajes.
- **Semanas pendientes:** si hay semanas publicadas que todavía no pasaron por el streaming, el
  motor las envía al arrancar.
- **Validación:** JSON ilegible, provincia desconocida, año o semana epidemiológica inválidos,
  enfermedad desconocida, casos, temperatura, humedad, lluvia o agua estancada fuera de rango, o
  una semana que aún no pasó por el batch van a `ingesta-errores` con el motivo. El dashboard los muestra en la pestaña **Alertas**.
- **Mensaje de alerta:** provincia, enfermedad, año, semana, horizonte, probabilidad, nivel,
  ranking, los factores que más pesaron y la hora en que se generó.

Para verlo en vivo: abre http://localhost:8082/dashboard/alertas y en otra terminal corre
`kadi reproducir 2026-40 2026-48 5`. Las barras del **Pulso de alertas** empiezan a aparecer en
segundos, y en http://localhost:8090 se ven los mensajes entrando a cada tópico.

---

## La API

`kadi-api` es una aplicación **Spring Boot 4 con WebFlux** (reactiva, sin bloquear hilos) y
arquitectura **hexagonal**: el núcleo (casos de uso y modelo de dominio) no conoce ni HTTP ni
PostgreSQL ni Kafka; se comunica con ellos por **puertos** (interfaces), y los **adaptadores**
los implementan.

| Capa | Qué contiene |
|---|---|
| Adaptadores de entrada | `VigilanciaController` (HTTP), `AlertasWebSocket`, consumidores de Kafka (`ConsumidorAlertas`, `ConsumidorErrores`), `BotTelegram` |
| Aplicación (casos de uso) | `ServicioConsultas`, `ServicioAlertas`, `ServicioIngesta`, `ServicioExplicacion`, `ServicioRedaccion`, `ServicioAnalista`, `ServicioAvisos`, `ServicioBoletin`, `Sincronia` |
| Dominio | `Alerta`, `Niveles`, `Enfermedades`, `ModeloLineal`, `Curvas`, `Razones`, `TextoExplicacion`... |
| Adaptadores de salida | `VistasBatchPostgres` y `HistorialAlertasPostgres` (R2DBC), `DifusorReactor`, `ModeloLenguajeOllama`, `MensajeriaTelegram`, `BoletinPdf` (PDFBox), `ColaErroresKafka` |

### Endpoints

Si no se indica la semana, se usa la última con datos. Las respuestas usan `snake_case` y los
errores siguen *Problem Details* (RFC 9457).

| Ruta | Qué devuelve | Quién la usa |
|---|---|---|
| `GET /api/estado` | Última semana con datos, última predicción, total de alertas y hora de la última | Landing, pestaña Alertas |
| `GET /api/provincias` | Las 24 provincias en GeoJSON con región, población y densidad | Mapa, población expuesta, radar |
| `GET /api/semanas?enfermedad=` | Semanas con datos | — |
| `GET /api/riesgo?enfermedad=&horizonte=&anio=&semana=` | Riesgo y ranking de las 24 provincias, con casos, umbral, lluvia y agua de la última semana | Mapa, ranking, KPIs, landing |
| `GET /api/series?enfermedad=&provincia=&horizonte=&desde=&hasta=` | Casos, umbral, brote, lluvia, agua, temperatura, humedad y probabilidad por semana; sin provincia, el total nacional | Gráficos de casos y lluvia, tendencias |
| `GET /api/resumen?enfermedad=` | Totales por año: casos, semanas con brote, máximo de provincias en brote y lluvia media | Tabla por año |
| `GET /api/metricas` y `GET /api/modelos` | Métricas de todos los candidatos y los modelos ganadores con sus variables más importantes | Pestaña Modelo, landing |
| `GET /api/modelos/pesos?enfermedad=&horizonte=` | Cuánto pesa cada variable: coeficiente × desviación estándar, normalizado | Landing ("Por qué ese riesgo") |
| `GET /api/metricas/curvas?enfermedad=&horizonte=` | Curvas ROC y precisión-recall de validación (2022–2024) y prueba (2025–2026), y el punto de aviso | Pestaña Modelo |
| `GET /api/explicacion?enfermedad=&provincia=` | El aporte de cada variable al riesgo de esa provincia | Chat, bot |
| `GET /api/explicacion/texto?enfermedad=&provincia=` | Lo mismo, redactado en un párrafo | Escenarios ("En resumen"), chat sin Ollama |
| `GET /api/simulador?enfermedad=&provincia=&factor_lluvia=&agua_pct=&delta_temperatura=&delta_humedad=` | Riesgo observado y riesgo con otro clima | Pestaña Escenarios |
| `GET /api/boletin?anio=&semana=` | Boletín semanal en PDF | Botón "Boletín PDF", landing |
| `POST /api/chat` | Respuesta del chat analista | Chat del dashboard |
| `GET /api/alertas?limite=` | Historial de alertas | Pestaña Alertas |
| `GET /api/alertas/en-vivo` y `ws://localhost:8081/ws/alertas` | Alertas en vivo, por SSE o WebSocket | Pestaña Alertas |
| `GET /api/ingesta/errores?limite=` y `GET /api/ingesta/resumen` | Mensajes rechazados y su conteo por tópico | Pestaña Alertas |

Ejemplo del chat:

```json
POST /api/chat
{
  "mensajes": [{ "rol": "usuario", "texto": "¿Qué provincia tiene más riesgo?" }],
  "contexto": { "enfermedad": "leptospirosis", "provincia": "13" }
}
```

El `contexto` es opcional: si la pregunta no dice la enfermedad, se usa la de las preguntas
anteriores, la del contexto o, si no hay ninguna, las dos.

### Las dos enfermedades en la misma semana

El pronóstico por defecto es a 3 semanas. Si el MSP todavía no publica la última gaceta de una
de las dos enfermedades, esa usa el de 4 semanas (clase `Sincronia`), para que la API, el bot,
el chat y el boletín muestren las dos para la **misma semana de pronóstico**. Si se pide
`horizonte` en la API, se respeta.

### Ejemplo de flujo de una petición

```mermaid
---
config:
  sequence:
    mirrorActors: false
---
sequenceDiagram
    actor Navegador
    participant N as nginx (web)
    participant C as VigilanciaController
    participant S as ServicioConsultas
    participant Y as Sincronia
    participant V as VistasBatchPostgres
    participant PG as PostgreSQL
    Navegador->>N: GET /api/riesgo?enfermedad=dengue
    N->>C: proxy a api:8081
    C->>S: riesgo(dengue, sin horizonte)
    S->>Y: ¿qué horizonte deja a las dos enfermedades en la misma semana?
    Y-->>S: 3 (o 4 si una va atrasada)
    S->>V: consulta reactiva (R2DBC)
    V->>PG: SELECT prediccion + semana_provincia
    PG-->>V: 24 filas
    V-->>S: Flux de RiesgoProvincia
    S-->>C: ordenadas por ranking
    C-->>N: 200 JSON
    N-->>Navegador: 200 JSON
```

| Paso | Qué ocurre | Si falla |
|---|---|---|
| 1. Navegador → nginx | La web y la API comparten origen: nginx sirve la web y reenvía `/api`, `/ws` y SSE al contenedor `api`. | `502` si la API no está arriba; la landing usa entonces su copia guardada. |
| 2. Controlador → servicio | Se validan los parámetros (enfermedad conocida, horizonte 2–4, provincia existente). | `400` con el detalle del parámetro. |
| 3. Servicio → PostgreSQL | La consulta es reactiva: no ocupa un hilo mientras espera a la base. | `404` si la semana o la provincia no existen. |
| 4. Respuesta | JSON en `snake_case`. | `500` con un mensaje genérico ante un error inesperado. |

---

## La web: landing y dashboard

`kadi-web` es una aplicación **React 19 + Vite + Tailwind**, con gráficos dibujados a mano en
**d3** (escalas, formas y proyección geográfica) y animaciones con **motion**. Se sirve con
**nginx**. Tiene dos rutas: `/` (landing) y `/dashboard/:seccion`.

### Landing

Presenta el proyecto con datos reales de la API: el mapa y las cinco provincias con más riesgo
de cada enfermedad ("Esta semana"), las nueve capacidades del sistema, el diagrama de las cinco
fuentes que entran y la prioridad que sale, las cinco fases con sus tecnologías, las cifras de
resultados y los documentos (boletín e informe). Si la API no responde en 3 segundos, usa una
copia guardada (`kadi-web/src/datos/respaldo.json`, generada con
`node scripts/instantanea.mjs`), así nunca abre vacía.

### Dashboard

La cabecera fija muestra la semana del pronóstico, el selector **Dengue / Leptospirosis** (que
cambia todo el dashboard) y el botón **Boletín PDF**. El riel de la izquierda lleva a las seis
secciones. Todo gráfico sale de la API: no hay datos ilustrativos.

| Sección | Gráfico | Qué muestra y cómo se forma | Endpoint |
|---|---|---|---|
| **Panorama** | Cuatro indicadores | Provincias en riesgo alto (con barras de las 24 probabilidades), en riesgo medio, casos nacionales de la última semana con su variación y las 12 semanas anteriores, y personas que viven en provincias en riesgo alto | `riesgo`, `series`, `provincias` |
| | Dónde está el riesgo | Mapa real de las 24 provincias (proyección Mercator de d3-geo, Galápagos en un recuadro): el color es el nivel y la intensidad, la probabilidad. Al lado, el **ranking** sincronizado con el mapa. Clic en una provincia muestra su probabilidad, sus casos y el botón para abrir su ficha | `riesgo`, `provincias` |
| | Población expuesta | Habitantes por nivel de riesgo, del país y de cada región (Costa, Sierra, Amazonía, Galápagos) | `riesgo`, `provincias` |
| **Provincia** | Riesgo según la anticipación | Tres anillos con la probabilidad a 2, 3 y 4 semanas | `riesgo` × 3 horizontes |
| | Probabilidad de brote en el tiempo | Lo que el modelo dijo cada semana del último año, con el año anterior punteado y las líneas de 15 % y 50 % | `series` |
| | Casos y lluvia | **Casos frente a la lluvia**: barras de casos (rojas en brote, rayadas si la semana aún no tiene gaceta y se estima), el umbral endémico punteado y la lluvia como área azul con su propio eje. Periodo de 6 meses a todo | `series` |
| | Radar de fuentes | Qué tan alta está cada fuente esta semana frente a su propia historia desde 2020 (percentil 0–100), comparable con otras dos provincias | `series`, `provincias` |
| | Lo que vio cada fuente | La última semana frente a la mediana desde 2020, fuente por fuente | `series`, `provincias` |
| **Escenarios** | ¿Y si cambia el clima? | Simulador: escenarios listos (clima real, lluvias fuertes, inundación, ola de calor, sequía) o a mano con cuatro controles. La API recalcula el riesgo con la regresión logística y lo ubica en un termómetro con las tres zonas | `simulador` |
| | En resumen | Por qué la provincia tiene ese riesgo y qué conviene hacer, redactado por el modelo de lenguaje | `explicacion/texto` |
| **Tendencias** | Casos en el Ecuador | Casos semanales del país frente a la lluvia media, con la tabla por año desplegable | `series`, `resumen` |
| | La época del año | Casos por semana epidemiológica, una línea por año: muestra en qué meses sube cada enfermedad | `series` |
| | Semanas en brote por provincia | Mapa de calor de 24 provincias × 26 semanas: rojo si hubo brote, gris más claro cuanto más cerca del umbral | `series` × 24 |
| **Modelo** | Los modelos, frente a frente | Radar con recall, precisión, F1, F2, AUC ROC y AUC PR de cada candidato | `metricas` |
| | Curva ROC / precisión-recall | Con la línea del azar, el punto desde el que KADI avisa y el área bajo la curva, en validación o en prueba | `metricas/curvas` |
| | Aciertos y errores | Matriz de confusión del modelo en uso: brotes avisados, sin aviso, falsas alarmas y calma acertada | `metricas` |
| | Por qué avisa desde 15 % | Recall y precisión según el umbral, comparando el 15 % con el 50 % | `metricas/curvas` |
| | Comparación de modelos | Tabla con todas las métricas, los episodios avisados y las semanas de aviso previo | `metricas` |
| **Alertas** | Pulso de alertas | Las últimas 48 alertas en orden de llegada; la altura es la probabilidad. Late en verde mientras el WebSocket está conectado | `ws/alertas`, `alertas`, `estado` |
| | Historial de alertas | De la más reciente a la más antigua, con filtro por nivel y los factores que más pesaron | `alertas`, `ws/alertas` |
| | Mensajes rechazados | Lo que el streaming apartó a `ingesta-errores`, con el motivo y el mensaje original | `ingesta/errores`, `ingesta/resumen` |
| | Bot de Telegram | Enlace, código QR para abrirlo en el teléfono y lista de comandos | — |

El mapa y el ranking cumplen los tres gráficos que pide el enunciado: **mapa de riesgo por
provincia (bajo, medio, alto)**, **evolución de los casos frente a la lluvia** y **ranking de
intervención**.

---

## El chat analista

Un orbe con la K, abajo a la derecha del dashboard, abre un chat que responde en español
preguntas sobre los datos de KADI. Lo responde un modelo de lenguaje **local** (Qwen 3.5 de 4B
en Ollama): ningún dato sale del equipo.

### Cómo se usa

| Acción | Cómo |
|---|---|
| Abrir el chat | Clic en el orbe, tecla `/` o `Ctrl+K` |
| Enviar una pregunta | `Enter` (con `Shift+Enter` se salta de línea) |
| Detener una consulta | Botón de detener mientras piensa |
| Cerrar el chat | `Esc` o la X. La conversación se conserva mientras no se recargue la página |
| **Reiniciar la conversación** | Botón **Nueva** en la cabecera del chat: borra los mensajes y apaga las provincias iluminadas en el mapa. Recargar la página también empieza de cero, porque la conversación solo vive en la memoria del navegador |

Cada sección sugiere preguntas propias ("¿Por qué Guayas tiene ese riesgo?", "¿Qué pasaría si
llueve el doble en Manabí?"). Las provincias que nombra la respuesta se iluminan en el mapa y
llevan a su ficha. Desde la ficha de una provincia, "Preguntar a KADI" abre el chat con la
pregunta ya escrita.

### Cómo responde

El modelo no contesta de memoria: usa **herramientas de solo lectura** (*function calling*)
que consultan las mismas vistas que el dashboard.

| Herramienta | Qué consulta |
|---|---|
| `ficha_provincia` | Riesgo a 2, 3 y 4 semanas, casos recientes y el porqué de una provincia |
| `riesgo_provincias` | El ranking con el resumen por nivel |
| `explicar_riesgo` | El aporte de cada variable al riesgo |
| `serie_casos` | Casos, umbral y lluvia semana a semana |
| `casos_por_anio` | Totales por año y provincia |
| `epoca_del_anio` | En qué semanas suele subir cada enfermedad |
| `metricas_modelo` | Recall, precisión y AUC del modelo |
| `simular_escenario` | El riesgo con otro clima |
| `alertas_recientes` | Las últimas alertas del streaming |
| `como_funciona_kadi` | Conceptos: qué es un brote, el canal endémico, los niveles |

```mermaid
---
config:
  sequence:
    mirrorActors: false
---
sequenceDiagram
    actor Usuario
    participant W as Chat del dashboard
    participant A as ServicioAnalista
    participant O as Ollama (Qwen 3.5)
    participant H as Herramientas
    participant PG as PostgreSQL
    Usuario->>W: ¿Por qué Guayas tiene riesgo alto?
    W->>A: POST /api/chat (últimos 12 mensajes + enfermedad y provincia en pantalla)
    A->>A: detecta enfermedad y provincias de la pregunta
    A->>O: pregunta + instrucciones + lista de herramientas
    loop hasta 4 rondas
        O-->>A: pide ficha_provincia(Guayas)
        A->>H: ejecuta con la enfermedad de la pregunta
        H->>PG: consulta las vistas del dashboard
        PG-->>H: filas
        H-->>A: resultado
        A->>O: resultado de la herramienta
    end
    O-->>A: respuesta en texto
    A->>A: compara cada cifra con los datos consultados
    alt alguna cifra no aparece o generaliza sin datos
        A->>O: pide reescribir (hasta 2 veces)
    end
    A-->>W: respuesta (verificada o marcada como no verificada)
    W-->>Usuario: texto con las provincias enlazadas y resaltadas en el mapa
```

Reglas que la API impone al modelo, no al revés:

- **La enfermedad la decide la pregunta**, aunque esté mal escrita ("lepto", "liptospirosis",
  "zoonosis"), o las preguntas anteriores, o la que se está mirando en el dashboard. El modelo no
  puede cambiarla.
- **Cada cifra se verifica**: si un número de la respuesta no está en los resultados de las
  herramientas, si generaliza por zonas ("toda la Costa"), si dice que "se esperan casos" (los
  casos son notificados, no un pronóstico) o si respondió sin consultar, se le pide reescribir.
  Si insiste, las frases con cifras inventadas se quitan y la respuesta sale marcada.
- **Límites:** hasta 12 mensajes de historia, 1 000 caracteres por mensaje, 4 rondas de
  herramientas y 2 correcciones.
- **Sin Ollama** la API responde `503`; el chat lo dice y ofrece la explicación de plantilla de
  la provincia elegida.

---

## El bot de Telegram

[@kadi_alertas_bot](https://t.me/kadi_alertas_bot) lleva KADI al teléfono: consultas al instante
y un aviso cuando el riesgo de una provincia sube.

### Activarlo en tu instalación

1. Crea un bot con [@BotFather](https://t.me/BotFather) y copia el token en `TELEGRAM_TOKEN`,
   dentro de `.env`.
2. Escríbele `/start`, busca el id del chat en `https://api.telegram.org/bot<token>/getUpdates`
   y cópialo en `TELEGRAM_CHAT_ID` (el chat de vigilancia, que recibe todos los avisos).
3. Vuelve a encender KADI.

### Comandos

| Comando | Qué responde |
|---|---|
| `/riesgo` | Las 5 provincias con más riesgo de cada enfermedad |
| `/riesgo d` o `/riesgo l` | Solo dengue o solo leptospirosis |
| `/riesgo Esmeraldas` | El riesgo de esa provincia en las dos enfermedades, a 2, 3 y 4 semanas |
| `/explica Guayas` | Por qué esa provincia tiene ese riesgo, con el cambio frente a la semana anterior y los casos recientes (`/explica Guayas l` para leptospirosis) |
| `/alertas` | Las provincias en riesgo alto y por qué |
| `/suscribir` | Recibir los avisos en ese chat |
| `/cancelar` | Dejar de recibirlos |
| `/ayuda` | La lista de comandos |

Las provincias se reconocen por su nombre, su código, su ciudad principal o abreviadas
("Santo Domingo", "sto", "Quito" para Pichincha).

### Cómo está conectado

El bot vive **dentro de la API**: no hay un servidor aparte ni hace falta abrir puertos. La API
le pregunta a Telegram por mensajes nuevos con *long polling* (`getUpdates`, que espera hasta
25 segundos a que llegue algo) y responde con `sendMessage`. Sin token, el bot no arranca y el
resto de KADI funciona igual.

```mermaid
---
config:
  sequence:
    mirrorActors: false
---
sequenceDiagram
    actor Persona
    participant TG as Telegram
    participant M as MensajeriaTelegram (API)
    participant B as ServicioAvisos
    participant Y as Sincronia
    participant C as ServicioConsultas
    participant R as ServicioRedaccion
    participant PG as PostgreSQL
    participant O as Ollama
    Persona->>TG: /explica Guayas
    M->>TG: getUpdates (espera hasta 25 s)
    TG-->>M: mensaje nuevo
    M->>B: comando /explica, argumento "Guayas"
    B->>B: reconoce la provincia (nombre, código o ciudad)
    B->>Y: misma semana de pronóstico para las dos enfermedades
    B->>C: riesgo, cambio semanal y casos recientes
    C->>PG: vistas del dashboard
    B->>R: párrafo de la provincia
    alt ya redactado para estos datos
        R->>PG: lo lee de la tabla redaccion
    else nuevo
        R->>O: redacta con temperatura 0
        R->>R: verifica cifra por cifra
        R->>PG: lo guarda
    end
    B->>M: título "🔴 Dengue en Guayas: riesgo alto" + párrafo
    M->>TG: sendMessage
    TG-->>Persona: respuesta
```

### Avisos automáticos

```mermaid
---
config:
  sequence:
    mirrorActors: false
---
sequenceDiagram
    participant K as Kafka alertas-riesgo
    participant A as ConsumidorAlertas
    participant B as ServicioAvisos
    participant PG as PostgreSQL
    participant TG as Telegram
    K->>A: alerta (Manabí, dengue, horizonte 3, 62 %, alto)
    A->>B: nueva alerta
    B->>PG: nivel anterior de Manabí en dengue
    alt primera alerta de la provincia
        B->>B: la toma como referencia, sin avisar
    else subió a alto, o de bajo a medio
        B->>PG: chat de vigilancia + suscriptores
        B->>TG: un mensaje a cada chat
        opt alguien bloqueó el bot
            B->>PG: lo quita de la lista
        end
    else siguió igual o bajó
        B->>B: no avisa
    end
```

- Se avisa **solo cuando el nivel sube**, nunca mientras sigue igual: así el chat no se llena
  durante una ola.
- Se usa **un solo horizonte** (3 semanas) para no avisar tres veces la misma provincia.
- La **primera alerta** de cada provincia es referencia, para no mandar 48 avisos de golpe al
  encender el streaming.
- Que un chat falle no deja sin aviso a los demás.

---

## Explicaciones redactadas y boletín PDF

### Por qué una provincia tiene ese riesgo

Con la regresión logística, el aporte de cada variable es su coeficiente por su valor
estandarizado. La API agrupa esos aportes por tema (**casos recientes, brotes recientes,
provincias vecinas, lluvia y clima, época y población**) y arma las razones en frases simples.

Con Ollama encendido, el modelo de lenguaje redacta un párrafo a partir de esas razones, con
**temperatura 0** (sin creatividad). Antes de mostrarlo, la API comprueba que **cada cifra del
texto exista en los datos**; si no, usa una plantilla fija con los mismos datos. Cada texto se
redacta **una sola vez por datos**: se guarda en la tabla `redaccion` con una huella SHA-256 de
los datos que lo originaron, y solo se vuelve a redactar cuando esos datos cambian. Al arrancar,
y luego cada 10 minutos, la API deja redactados el boletín y las explicaciones de las provincias
para que nadie espere.

### Boletín semanal

`GET /api/boletin` genera un PDF (Apache PDFBox) con la carátula, el mapa de riesgo, el ranking
de las dos enfermedades, los puntos clave y recomendaciones. Si una enfermedad va atrasada, la
carátula dice hasta qué día hay datos. Se abre desde el botón **Boletín PDF** del dashboard y
desde la landing.

---

## Nuestro logo

El logo de KADI tiene dos partes: el **isotipo** y las letras.

- **El isotipo es una K tumbada.** Si a una K se le gira el trazo vertical hasta acostarlo, queda
  arriba una barra horizontal y, debajo, dos brazos que salen de un mismo vértice.
- **La barra de arriba es la línea ecuatorial.** Es un trazo fluido, más grueso al centro y fino
  en los extremos, como una línea que cruza el mapa: el Ecuador, el país que vigila KADI.
- **Los dos brazos son las dos enfermedades.** Dengue y leptospirosis nacen del mismo punto (el
  agua estancada después de la lluvia) y se abren hacia abajo, como se abre un brote si nadie lo
  detiene a tiempo.
- **Las letras KADI** son geométricas y rectas, de trazo uniforme, para contrastar con la curva
  del isotipo: lo orgánico del fenómeno y lo exacto del dato.

El logo existe en blanco (para fondos oscuros, como la web) y en negro (para documentos) en
`docs/brand/`: logo completo, isotipo solo y letras solas. La K tumbada también es el botón del
chat, el ícono de la pestaña del navegador y la imagen del bot de Telegram.

---

## Tecnologías utilizadas

| Tecnología | Versión | Uso en el proyecto |
|---|---|---|
| Docker Compose | — | Todo el clúster con un solo comando |
| Apache Hadoop (HDFS) | 3.4.2 | Zonas `/raw`, `/processed` y `/models` |
| Apache Kafka (KRaft) | 4.2.2 | Cinco tópicos, productores y consumidores |
| Kafka UI (kafbat) | 1.5.1 | Ver tópicos y mensajes |
| Apache Spark | 3.5.10 (Java 17, Scala 2.12) | Batch, MLlib y Structured Streaming |
| MLflow | 3.18.1 | Registro de corridas de entrenamiento |
| PostgreSQL + PostGIS | 17 + 3.7 | Capa de servicio, geometrías de las provincias y alertas |
| Spring Boot (WebFlux, R2DBC, Kafka) | 4.2.0 | API reactiva, WebSocket, SSE y bot |
| Apache PDFBox | — | Boletín en PDF |
| Ollama + Qwen 3.5 4B (q8_0) | 0.40.21 | Explicaciones redactadas y chat |
| Python + pdfplumber | 0.11.11 | Lectura de las gacetas del MSP |
| Earth Engine API | — | CHIRPS y Sentinel-1 |
| React | 19 | Landing y dashboard |
| Vite + TypeScript | 8 + 7 | Compilación de la web |
| Tailwind CSS | 4 | Estilos |
| d3 (geo, scale, shape) | 3–4 | Mapa y gráficos |
| motion | 15 | Animaciones |
| nginx | 1.29 | Servir la web y reenviar `/api` y `/ws` |
| GitHub Actions | — | Compilación y pruebas en cada push |

---

## Estructura del proyecto

```text
kadi-ec/
├── docker-compose.yml          # El clúster: HDFS, Kafka, Spark, motor, PostgreSQL, API, web, MLflow y Ollama
├── docker-compose.gpu.yml      # GPU NVIDIA para Ollama (opcional)
├── .env.example                # Configuración por defecto (32 GB) y perfil ligero (12 GB)
├── kadi.cmd, kadi.sh           # encender | apagar | estado | actualizar | reproducir | registro | construir
├── scripts/kadi.ps1            # Lo que ejecuta kadi.cmd en Windows
├── infra/
│   ├── motor/motor.py          # Orquestador: prepara lo que falta y enciende el streaming
│   ├── hdfs/init-hdfs.sh       # Crea /raw, /processed y /models
│   ├── kafka/create-topics.sh  # Crea los cinco tópicos
│   ├── spark/                  # spark-defaults.conf
│   └── hadoop/                 # Configuración de Hadoop
├── ingestion/                  # Ingesta en Python
│   ├── msp/                    # Descarga y lectura de las gacetas (pdfplumber)
│   ├── clima/                  # Open-Meteo
│   ├── satelite/               # CHIRPS y Sentinel-1 en Earth Engine, CHIRPS reciente de UCSB
│   ├── cartografia/            # Límites de HDX y población
│   ├── validacion/             # OpenDengue y reporte de calidad
│   └── comun/                  # Provincias y calendario de semanas epidemiológicas
├── kadi-core/                  # Spark en Java 17 (Gradle)
│   ├── kadi-common/            # Provincias, vecinos, regiones, niveles y regla de brote
│   ├── kadi-batch/             # BatchApp: limpieza, canal endémico y variables
│   ├── kadi-ml/                # MlApp: entrenamiento, calibración y métricas
│   ├── kadi-producers/         # ReplayApp: productores de Kafka
│   ├── kadi-streaming/         # StreamingApp: riesgo en vivo hacia alertas-riesgo
│   └── kadi-serving/           # ServicioApp: publica en PostgreSQL/PostGIS
├── kadi-api/                   # Spring Boot WebFlux: API, WebSocket, chat, bot y boletín
├── kadi-web/                   # React + Vite: landing y dashboard, servido con nginx
├── informe/                    # Código de las figuras del informe (curvas ROC y PR)
└── docs/
    ├── brand/                  # Logo, isotipo y letras en blanco y negro
    └── informe/figuras/        # Figuras generadas para el informe
```

---

## Pruebas e integración continua

El proyecto trae **116 pruebas automáticas**:

| Módulo | Pruebas | Qué garantizan |
|---|---:|---|
| `kadi-api` | 64 | Endpoints y sus errores, verificación de cifras del chat y de las explicaciones, comandos y avisos del bot, sincronía de horizontes, curvas ROC y PR, simulador y boletín |
| `kadi-core` | 16 | Regla de brote, niveles, provincias y vecinos, calibración, métricas y anticipación |
| `kadi-web` | 36 | Resumen de la semana, cifras de la landing, formatos y respaldo cuando la API no responde |

```bash
cd kadi-core && ./gradlew test      # Spark: batch, modelo y streaming
cd kadi-api  && ./gradlew test      # API
cd kadi-web  && npm ci && npm test  # Web
```

**GitHub Actions** (`.github/workflows/ci.yml`) corre en cada push cuatro trabajos: compila y
prueba `kadi-core`, compila y prueba la API y construye su imagen de Docker, compila y prueba
la web, y valida el `docker-compose.yml` y los scripts de infraestructura.

---

## Alcance y limitaciones

- **Datos preliminares.** El MSP corrige sus gacetas con el tiempo; las cifras dependen de la
  fecha de corte.
- **Resolución provincial.** Un brote en un cantón se diluye en el total de una provincia
  grande. El análisis por cantón requiere datos que el MSP no publica en abierto.
- **Casos notificados, no casos reales.** Las gacetas cuentan lo que llega al sistema de
  vigilancia; el subregistro varía entre provincias.
- **Leptospirosis tiene pocos casos**, así que su recall y su precisión son más bajos que los de
  dengue.
- **Agua estancada.** Sentinel-1 no pasa todas las semanas por todas las provincias; si la imagen
  cubre menos de la mitad de la provincia, el dato queda vacío y se imputa.
- **Un solo equipo.** Los tres DataNodes y los dos workers de Spark corren en la misma máquina:
  la replicación demuestra el mecanismo y protege si se cae un contenedor, pero no si falla el
  equipo. Kafka usa un broker con factor de replicación 1.
- **El modelo de lenguaje solo redacta.** Los números salen siempre de los datos y se verifican;
  el chat y las explicaciones no hacen pronósticos propios.

---

## Integrantes

| Integrante | Participación |
|---|---|
| Karel Lázaro González Ruiz | Desarrollo y documentación |
| Juan Diego Sotomayor Jiménez | Desarrollo y documentación |

Procesamiento Masivo de Datos, UEES, 2026.

---

## Licencia

Proyecto desarrollado con fines académicos para la asignatura Procesamiento Masivo de Datos de
la Universidad de Especialidades Espíritu Santo. Los datos epidemiológicos pertenecen al
Ministerio de Salud Pública del Ecuador; CHIRPS, Sentinel-1 (Copernicus), Open-Meteo, HDX,
INEC y OpenDengue conservan sus propias licencias.
