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

> KADI es un modelo académico para priorizar la vigilancia por provincia. Los casos que
> publica el MSP son **preliminares** y pueden cambiar con cada revisión. Consulta la
> [fecha de corte](#fecha-de-corte) al comparar cifras.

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
- [Capturas](#capturas)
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

El recorrido se lee de izquierda a derecha. Spark prepara los datos y entrena los modelos.
La API consulta los resultados publicados en PostgreSQL y recibe por Kafka las alertas
que calcula el streaming.

<p align="center">
  <img src="docs/diagramas/arquitectura.svg" width="760" alt="Cinco fases numeradas: ingesta, batch, modelo, streaming y servicio.">
</p>

| Fase | Qué hace | Código |
|---|---|---|
| **1.&nbsp;Ingesta** | Lee las 692 gacetas del MSP y descarga lluvia, clima, radar y población. Guarda los datos en `/raw`. | [Python](ingestion/) |
| **2.&nbsp;Batch** | Une los datos por provincia y semana desde 2020. Calcula el canal endémico y guarda las variables en Parquet. | [Spark batch](kadi-core/kadi-batch/) |
| **3.&nbsp;Modelo** | Compara cuatro modelos y una línea base por enfermedad y horizonte. Guarda la selección y las métricas en `/models`. | [Spark MLlib](kadi-core/kadi-ml/) |
| **4.&nbsp;Streaming** | Reproduce las semanas por Kafka. Spark calcula el riesgo y publica alertas por provincia en `alertas-riesgo`. | [Productores](kadi-core/kadi-producers/) · [Streaming](kadi-core/kadi-streaming/) |
| **5.&nbsp;Servicio** | Spark publica en PostgreSQL con PostGIS. La API sirve al dashboard, recibe las alertas e integra Telegram y Ollama. | [Publicación](kadi-core/kadi-serving/) · [API](kadi-api/) · [Web](kadi-web/) |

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
| **Nivel de riesgo** | Bajo (menos de 15 %), medio (desde 15 % hasta menos de 50 %) y alto (50 % o más). |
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
| Web | [localhost:8082](http://localhost:8082) | Landing y [dashboard](http://localhost:8082/dashboard) |
| API | [localhost:8081](http://localhost:8081) | Datos JSON, boletín PDF y alertas en vivo |
| HDFS | [localhost:9870](http://localhost:9870) | Explorar `/raw`, `/processed` y `/models` |
| Spark | [localhost:8080](http://localhost:8080) | El máster y sus dos workers |
| Job de streaming | [localhost:4040](http://localhost:4040) | Los micro-lotes de Structured Streaming |
| Historial de Spark | [localhost:18080](http://localhost:18080) | Jobs de batch y entrenamiento terminados |
| Kafka UI | [localhost:8090](http://localhost:8090) | Tópicos, particiones y mensajes |
| MLflow | [localhost:5000](http://localhost:5000) o `MLFLOW_PUERTO` | Corridas, parámetros y métricas |
| Kafka | `localhost:9094` | Para conectar un cliente desde la PC |
| PostgreSQL | `localhost:5432` | Usuario y clave `kadi` |
| Ollama | `localhost:11434` (con el perfil `llm`) | El modelo de lenguaje local |
| Bot de Telegram | [@kadi_alertas_bot](https://t.me/kadi_alertas_bot) | Consultas y avisos en el teléfono |
| Repositorio | [kadi-ec](https://github.com/karelgonzalezruiz/kadi-ec) | Código fuente |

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

El diagrama muestra el primer arranque, cuando todavía hay que preparar los datos y el modelo.

<p align="center">
  <img src="docs/diagramas/arranque.svg" width="760" alt="Secuencia del primer arranque: el usuario ejecuta kadi encender y el motor prepara los datos e inicia el streaming.">
</p>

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

| Ruta en HDFS | Contenido |
|---|---|
| `/raw` | Lo descargado, tal cual: tablas de las gacetas, clima, lluvia, radar, población, límites y el calendario de semanas |
| `/processed` | Tablas Parquet de casos, clima, variables y predicciones. Las tablas semanales se particionan por `anio` y `semana`. |
| `/models` | Modelos ganadores por enfermedad y horizonte, la regresión logística de cada uno, umbrales, calibraciones y la tabla de métricas |
| `/checkpoints/streaming` | Posición de lectura de Kafka que Spark usa para reanudar el streaming. |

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

Para **cada enfermedad y horizonte** (seis combinaciones), `MlApp` (`kadi-core/kadi-ml`)
compara tres algoritmos de Spark MLlib, su ensamble y una línea base de persistencia.

| Candidato | Qué es |
|---|---|
| **Regresión logística** | Lineal, con regularización L2. Además de competir, se exporta siempre: con ella se explica cada pronóstico y funciona el simulador. |
| **Random Forest** | Muchos árboles de decisión entrenados con muestras distintas que votan. |
| **GBT** | Árboles que se entrenan uno tras otro, cada uno corrigiendo al anterior. |
| **Ensamble** | El promedio de los tres anteriores. |
| **Persistencia** | La línea base: "si hoy hay brote, dentro de *h* semanas también". |

<p align="center">
  <img src="docs/diagramas/modelo.svg" width="760" alt="Validación en tres cortes temporales, selección por AUC PR, calibración y preparación del modelo de producción.">
</p>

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
- **Por qué se prioriza el recall.** Un brote sin aviso reduce el tiempo para preparar una
  intervención. KADI usa el 15 % como umbral de aviso para detectar más brotes, a cambio de
  aceptar más falsas alarmas.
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

### Curvas ROC y precisión-recall

Una figura por enfermedad con los tres horizontes: arriba la curva ROC y abajo la de precisión
frente a recall. La línea gris punteada es la validación walk-forward (2022–2024); la negra, la
prueba fuera de muestra (2025–2026). El punto rojo marca el umbral desde el que KADI avisa
(15 %) y el cuadrado, la persistencia. Las genera `scripts/curvas.py` desde PostgreSQL.

<p align="center">
  <img src="docs/figuras/modelo/curvas-dengue.png" width="900" alt="Curvas ROC y precisión-recall del modelo de dengue a 2, 3 y 4 semanas, en validación y en prueba.">
</p>

<p align="center">
  <img src="docs/figuras/modelo/curvas-leptospirosis.png" width="900" alt="Curvas ROC y precisión-recall del modelo de leptospirosis a 2, 3 y 4 semanas, en validación y en prueba.">
</p>

### Lectura de los resultados

- Para dengue a 3 semanas, la regresión logística supera a la persistencia en
  **recall (+12,8 puntos porcentuales)** y **AUC PR (0,701 frente a 0,585)**. Estas métricas
  se calculan por semana. La última columna cuenta episodios con aviso previo.
- Random Forest y GBT avisan más episodios a 3 semanas para ambas enfermedades. En dengue
  aciertan el 38,9 % y el 36,2 % de sus avisos, respectivamente, frente al 50,4 % de la
  regresión logística. La selección se basa en AUC PR durante la validación temporal.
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
Cada tipo de dato tiene su productor (clima, agua y casos), basado en `Replayer`. Los
productores usan `acks=all` e idempotencia para evitar duplicados en los reintentos de envío.

### Qué pasa con un dato, de Kafka a la pantalla

Es el flujo que pide el enunciado: **dato en Kafka → Spark → alerta → dashboard**.

<p align="center">
  <img src="docs/diagramas/streaming.svg" width="760" alt="Actividades de una semana válida: los productores publican en Kafka, Spark calcula el riesgo y la API envía la alerta al dashboard.">
</p>

Detalles que importan:

- **Micro-lotes de 5 segundos** con `foreachBatch`: cada lote se procesa como un DataFrame de
  Spark y se reutiliza exactamente el mismo modelo del batch.
- **Checkpoint en HDFS.** Spark guarda la posición de lectura en `/checkpoints/streaming`
  y la usa para reanudar el consumo de Kafka al reiniciar.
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
errores siguen *Problem Details* (RFC 9457). Los nombres debajo de cada ruta son sus parámetros
de consulta.

| Ruta | Qué devuelve y dónde se usa |
|---|---|
| GET `/api/estado` | Última semana, última predicción, total de alertas y hora de la última. Se usa en la landing y en **Alertas**. |
| GET `/api/provincias` | GeoJSON de las 24 provincias con región, población y densidad. Alimenta el mapa, la población expuesta y el radar. |
| GET `/api/semanas`<br>`enfermedad` | Semanas con datos. |
| GET `/api/riesgo`<br>`enfermedad`, `horizonte`, `anio`, `semana` | Riesgo por provincia, con casos, umbral, lluvia y agua. Alimenta el mapa, el ranking y los indicadores de la landing y el dashboard. |
| GET `/api/series`<br>`enfermedad`, `provincia`, `horizonte`, `desde`, `hasta` | Casos, umbral, brotes, clima y riesgo por semana para los gráficos. Sin provincia, devuelve el agregado nacional. |
| GET `/api/resumen`<br>`enfermedad` | Casos, semanas con brote, máximo de provincias en brote y lluvia media para la tabla por año. |
| GET `/api/metricas` | Métricas de los candidatos para **Modelo** y la landing. |
| GET `/api/modelos` | Modelos ganadores y variables más importantes para **Modelo** y la landing. |
| GET `/api/modelos/pesos`<br>`enfermedad`, `horizonte` | Peso de cada variable (coeficiente × desviación estándar, normalizado) para «Por qué ese riesgo». |
| GET `/api/metricas/curvas`<br>`enfermedad`, `horizonte` | Curvas ROC y de precisión frente a recall en 2022–2024 y 2025–2026, con el punto de aviso, en **Modelo**. |
| GET `/api/explicacion`<br>`enfermedad`, `provincia` | Aporte de cada variable al riesgo para el chat y el bot. |
| GET `/api/explicacion/texto`<br>`enfermedad`, `provincia` | Explicación redactada del riesgo para **Escenarios** y el chat sin Ollama. |
| GET `/api/simulador`<br>`enfermedad`, `provincia`, `factor_lluvia`, `agua_pct`, `delta_temperatura`, `delta_humedad` | Riesgo observado y simulado para **Escenarios**. |
| GET `/api/boletin`<br>`anio`, `semana` | Boletín semanal en PDF desde la landing. |
| POST `/api/chat` | Respuesta del chat analista del dashboard. |
| GET `/api/alertas`<br>`limite` | Historial en la pestaña **Alertas**. |
| WebSocket `/ws/alertas` | Alertas en vivo para el dashboard. |
| GET `/api/ingesta/errores`<br>`limite` | Mensajes rechazados que muestra **Alertas**. |
| GET `/api/ingesta/resumen` | Conteo de rechazos por tópico que muestra **Alertas**. |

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

El ejemplo consulta `GET /api/riesgo?enfermedad=dengue` sin pedir un horizonte. La API
resuelve la semana objetivo, consulta PostgreSQL y devuelve el ranking de las 24 provincias.

<p align="center">
  <img src="docs/diagramas/consulta-riesgo.svg" width="760" alt="Secuencia de una consulta de riesgo exitosa desde el navegador hasta PostgreSQL y de regreso como JSON.">
</p>

| Paso | Qué ocurre | Si falla |
|---|---|---|
| 1. Navegador → nginx | La web y la API comparten origen: nginx sirve la web y reenvía `/api` y `/ws` al contenedor `api`. | `502` si la API no está arriba; la landing usa entonces su copia guardada. |
| 2. Controlador → servicio | Se validan los parámetros (enfermedad conocida, horizonte 2–4, provincia existente). | `400` con el detalle del parámetro. |
| 3. Servicio → PostgreSQL | La consulta es reactiva: no ocupa un hilo mientras espera a la base. | `404` si la semana o la provincia no existen. |
| 4. Respuesta | JSON en `snake_case`. | `500` con un mensaje genérico ante un error inesperado. |

---

## La web: landing y dashboard

`kadi-web` es una aplicación **React 19 + Vite + Tailwind**, con gráficos dibujados a mano en
**d3** (escalas, formas y proyección geográfica) y animaciones con **motion**. Se sirve con
**nginx**. Tiene dos rutas: `/` (landing) y `/dashboard/:seccion`.

### Landing

| Pantalla de carga | Inicio |
|---|---|
| <img src="docs/figuras/landing/carga.png" alt="Logo de KADI en la pantalla de carga" width="100%"> | <img src="docs/figuras/landing/inicio.png" alt="Portada de la landing con las provincias en riesgo alto de la semana" width="100%"> |
| Al entrar por primera vez, el logo aparece de izquierda a derecha y se desvanece. | La portada con las provincias en riesgo alto de la semana y una vista del dashboard. |

| ¿Qué es un brote? | Esta semana |
|---|---|
| <img src="docs/figuras/landing/que-es-un-brote.png" alt="Ventana que explica qué es un brote con el dengue de Guayas" width="100%"> | <img src="docs/figuras/landing/esta-semana.png" alt="Mapa de riesgo y las cinco provincias con más riesgo de cada enfermedad" width="100%"> |
| El botón «¿Qué es un brote?» explica la regla del umbral con el dengue de Guayas del último año. | El mapa de riesgo y las cinco provincias con más riesgo de dengue y de leptospirosis. |

| Qué hace | Qué hace (continuación) |
|---|---|
| <img src="docs/figuras/landing/que-hace-1.png" alt="Capacidades del sistema: pronóstico, ranking y por qué ese riesgo" width="100%"> | <img src="docs/figuras/landing/que-hace-2.png" alt="Simulador, chat, alertas en vivo, boletín, historial y avisos por Telegram" width="100%"> |
| Las capacidades de KADI, cada una con datos reales: pronóstico, ranking y por qué ese riesgo. | Simulador, chat con IA local, alertas en vivo, boletín, historial y avisos por Telegram. |

| Datos | Menú de Fases |
|---|---|
| <img src="docs/figuras/landing/datos.png" alt="Las cinco fuentes que entran a KADI y la prioridad que sale" width="100%"> | <img src="docs/figuras/landing/menu-fases.png" alt="Menú desplegable de la barra con las cinco fases" width="100%"> |
| Las cinco fuentes que entran y la prioridad de la semana que sale. | El menú de la barra lleva directo a cada una de las cinco fases. |

| Fases · Ingesta | Fases · Batch |
|---|---|
| <img src="docs/figuras/landing/fases-ingesta.png" alt="Fase de ingesta con Python y Earth Engine" width="100%"> | <img src="docs/figuras/landing/fases-batch.png" alt="Fase batch con HDFS y Parquet" width="100%"> |
| Python descarga las gacetas, el clima, la lluvia y el agua estancada, y deja todo en `/raw` de HDFS. | Spark limpia y une las fuentes, calcula el canal endémico y guarda las variables en Parquet. |

| Fases · Modelo | Fases · Streaming |
|---|---|
| <img src="docs/figuras/landing/fases-modelo.png" alt="Fase de modelo con Spark MLlib y MLflow" width="100%"> | <img src="docs/figuras/landing/fases-streaming.png" alt="Fase de streaming con Kafka y Telegram" width="100%"> |
| Spark MLlib entrena los candidatos para 2, 3 y 4 semanas y MLflow registra cada corrida. | Kafka lleva cada semana nueva a Spark Structured Streaming, que publica la alerta. |

| Fases · Servicio | Resultados |
|---|---|
| <img src="docs/figuras/landing/fases-servicio.png" alt="Fase de servicio con PostgreSQL y Ollama" width="100%"> | <img src="docs/figuras/landing/resultados.png" alt="Seis cifras de resultados del sistema" width="100%"> |
| La API entrega el riesgo desde PostgreSQL/PostGIS y el modelo de lenguaje local explica cada pronóstico. | Las cifras del sistema: años de datos, provincias, registros, brotes detectados, AUC y mensajes del streaming. |

| Blog | Cierre |
|---|---|
| <img src="docs/figuras/landing/blog.png" alt="Tarjetas del boletín semanal y del informe final" width="100%"> | <img src="docs/figuras/landing/cierre.png" alt="Cierre de la landing con los botones al dashboard y a Telegram" width="100%"> |
| El boletín de la semana y el informe final del proyecto, con su portada, listos para abrir en PDF. | El cierre invita a abrir el dashboard o a recibir los avisos por Telegram. |

| Pie de página |
|---|
| <img src="docs/figuras/landing/pie.png" alt="Pie de página con los enlaces del producto y del proyecto" width="100%"> |
| Los enlaces al dashboard, el boletín y el bot, los integrantes y el código en GitHub. |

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

<p align="center">
  <img src="docs/diagramas/chat.svg" width="760" alt="Secuencia de una consulta sobre Guayas: el chat envía la pregunta, la API consulta los datos y devuelve la respuesta verificada.">
</p>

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

<p align="center">
  <img src="docs/diagramas/telegram.svg" width="760" alt="Casos de uso del bot: una persona consulta el riesgo, pide explicaciones, gestiona su suscripción y recibe avisos.">
</p>

### Avisos automáticos

El bot compara el nivel recibido con el anterior para la misma provincia y enfermedad.
Usa un solo horizonte, de **3 semanas por defecto**, para que la comparación sea consistente.

<p align="center">
  <img src="docs/diagramas/avisos.svg" width="760" alt="Decisión de aviso: el primer nivel queda como referencia. Si el riesgo sube, el bot notifica al chat de vigilancia y a los suscriptores.">
</p>

Cada aviso va al chat de vigilancia y a los chats suscritos. Si falla el envío a un chat,
el bot continúa con los demás.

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

## Capturas

KADI funcionando, con el pronóstico para la semana del 20 al 26 de diciembre de 2026. Las capturas de
la web son de pantalla completa en 3840 × 2160 (1536 × 864 a escala 2,5); las de Telegram Web
muestran solo el chat, a la misma escala, y las del bot en el teléfono son de un iPhone 15 Pro. Están en `docs/figuras/`, una carpeta por parte de la app.

### Landing

| Inicio | ¿Qué es un brote? |
|---|---|
| <img src="docs/figuras/landing/inicio.png" alt="Portada de la landing con las provincias en riesgo alto de la semana" width="100%"> | <img src="docs/figuras/landing/que-es-un-brote.png" alt="Ventana que explica qué es un brote con el dengue de Guayas" width="100%"> |
| La portada con las provincias en riesgo alto de la semana y una vista del dashboard. | El botón «¿Qué es un brote?» explica la regla del umbral con el dengue de Guayas del último año. |

| Esta semana | Qué hace |
|---|---|
| <img src="docs/figuras/landing/esta-semana.png" alt="Mapa de riesgo y las cinco provincias con más riesgo de cada enfermedad" width="100%"> | <img src="docs/figuras/landing/que-hace-1.png" alt="Capacidades del sistema: pronóstico, ranking y por qué ese riesgo" width="100%"> |
| El mapa de riesgo y las cinco provincias con más riesgo de dengue y de leptospirosis. | Las capacidades de KADI, cada una con datos reales: pronóstico, ranking y por qué ese riesgo. |

| Qué hace (continuación) | Datos |
|---|---|
| <img src="docs/figuras/landing/que-hace-2.png" alt="Simulador, chat, alertas en vivo, boletín, historial y avisos por Telegram" width="100%"> | <img src="docs/figuras/landing/datos.png" alt="Las cinco fuentes que entran a KADI y la prioridad que sale" width="100%"> |
| Simulador, chat con IA local, alertas en vivo, boletín, historial y avisos por Telegram. | Las cinco fuentes que entran y la prioridad de la semana que sale. |

| Fases · Ingesta | Fases · Batch |
|---|---|
| <img src="docs/figuras/landing/fases-ingesta.png" alt="Fase de ingesta con Python y Earth Engine" width="100%"> | <img src="docs/figuras/landing/fases-batch.png" alt="Fase batch con HDFS y Parquet" width="100%"> |
| Python descarga las gacetas, el clima, la lluvia y el agua estancada, y deja todo en `/raw` de HDFS. | Spark limpia y une las fuentes, calcula el canal endémico y guarda las variables en Parquet. |

| Fases · Modelo | Fases · Streaming |
|---|---|
| <img src="docs/figuras/landing/fases-modelo.png" alt="Fase de modelo con Spark MLlib y MLflow" width="100%"> | <img src="docs/figuras/landing/fases-streaming.png" alt="Fase de streaming con Kafka y Telegram" width="100%"> |
| Spark MLlib entrena los candidatos para 2, 3 y 4 semanas y MLflow registra cada corrida. | Kafka lleva cada semana nueva a Spark Structured Streaming, que publica la alerta. |

| Fases · Servicio | Resultados |
|---|---|
| <img src="docs/figuras/landing/fases-servicio.png" alt="Fase de servicio con PostgreSQL y Ollama" width="100%"> | <img src="docs/figuras/landing/resultados.png" alt="Seis cifras de resultados del sistema" width="100%"> |
| La API entrega el riesgo desde PostgreSQL/PostGIS y el modelo de lenguaje local explica cada pronóstico. | Las cifras del sistema: años de datos, provincias, registros, brotes detectados, AUC y mensajes del streaming. |

| Blog |
|---|
| <img src="docs/figuras/landing/blog.png" alt="Tarjetas del boletín semanal y del informe final" width="100%"> |
| El boletín de la semana y el informe final del proyecto, listos para abrir en PDF. |

### Dashboard

| Panorama | Panorama · Mapa y ranking |
|---|---|
| <img src="docs/figuras/dashboard/panorama.png" alt="Panorama con los cuatro indicadores y el mapa" width="100%"> | <img src="docs/figuras/dashboard/panorama-mapa.png" alt="Mapa de riesgo de las 24 provincias con el ranking" width="100%"> |
| La cabecera con la semana, el selector de enfermedad y el boletín; debajo, los cuatro indicadores. | El mapa de las 24 provincias por nivel de riesgo, con el ranking sincronizado. |

| Panorama · Población expuesta | Panorama · Leptospirosis |
|---|---|
| <img src="docs/figuras/dashboard/panorama-poblacion.png" alt="Población expuesta por nivel de riesgo y región" width="100%"> | <img src="docs/figuras/dashboard/leptospirosis.png" alt="Panorama con leptospirosis seleccionada" width="100%"> |
| Cuántas personas viven en provincias con riesgo alto, medio o bajo, en el país y en cada región. | Con **Leptospirosis** en el selector cambia todo el dashboard: indicadores, mapa y ranking. |

| Provincia | Provincia · Casos y lluvia |
|---|---|
| <img src="docs/figuras/dashboard/provincia.png" alt="Ficha de Guayas con los anillos de riesgo y la probabilidad en el tiempo" width="100%"> | <img src="docs/figuras/dashboard/provincia-casos.png" alt="Casos de dengue en Guayas frente a la lluvia y el umbral endémico" width="100%"> |
| La ficha de Guayas: el riesgo a 2, 3 y 4 semanas y lo que dijo el modelo cada semana del último año. | Casos de cada semana frente al umbral endémico y la lluvia; en rojo, las semanas en brote. |

| Provincia · Fuentes | Escenarios |
|---|---|
| <img src="docs/figuras/dashboard/provincia-fuentes.png" alt="Radar de fuentes y tabla de lo que vio cada fuente" width="100%"> | <img src="docs/figuras/dashboard/escenarios.png" alt="Simulador con el escenario de inundación aplicado" width="100%"> |
| Qué tan alta está cada fuente frente a su historia, comparada con otras provincias, y su valor de la semana. | El simulador con el escenario **Inundación** aplicado y el resumen redactado de la provincia. |

| Tendencias | Tendencias · Época del año |
|---|---|
| <img src="docs/figuras/dashboard/tendencias.png" alt="Casos semanales de dengue del país frente a la lluvia" width="100%"> | <img src="docs/figuras/dashboard/tendencias-epoca.png" alt="Casos por semana epidemiológica, una línea por año" width="100%"> |
| Casos semanales del país frente a la lluvia media. | Casos por semana epidemiológica, un año por línea: en qué meses sube el dengue. |

| Tendencias · Semanas en brote | Modelo |
|---|---|
| <img src="docs/figuras/dashboard/tendencias-brotes.png" alt="Mapa de calor de semanas en brote por provincia" width="100%"> | <img src="docs/figuras/dashboard/modelo.png" alt="Radar de los modelos candidatos y curva ROC" width="100%"> |
| Las 24 provincias en las últimas 26 semanas: rojo si hubo brote. | Los candidatos frente a frente y la curva ROC del modelo en uso, con el punto desde el que avisa. |

| Modelo · Aciertos y umbral | Modelo · Comparación |
|---|---|
| <img src="docs/figuras/dashboard/modelo-aciertos.png" alt="Matriz de confusión y recall y precisión según el umbral" width="100%"> | <img src="docs/figuras/dashboard/modelo-comparacion.png" alt="Tabla de comparación de los modelos" width="100%"> |
| Brotes avisados, sin aviso, falsas alarmas y calma acertada; y por qué avisa desde 15 %. | Todas las métricas de cada candidato, con los episodios avisados y las semanas de aviso previo. |

| Alertas | Alertas · Rechazados y bot |
|---|---|
| <img src="docs/figuras/dashboard/alertas.png" alt="Pulso de alertas e historial" width="100%"> | <img src="docs/figuras/dashboard/alertas-rechazados.png" alt="Mensajes rechazados por el streaming y tarjeta del bot de Telegram" width="100%"> |
| El pulso de las últimas 48 alertas del streaming y el historial con su nivel. | Los mensajes que el streaming apartó, con su motivo, y el acceso al bot con su código QR. |

### Chat analista

| Provincias en riesgo alto | Por qué Guayas tiene ese riesgo |
|---|---|
| <img src="docs/figuras/chat/riesgo-alto.png" alt="El chat responde qué provincias tienen riesgo alto y el mapa las ilumina" width="100%"> | <img src="docs/figuras/chat/por-que-guayas.png" alt="El chat explica por qué Guayas tiene riesgo alto" width="100%"> |
| Responde con la probabilidad y los casos de cada provincia, y el mapa ilumina las que nombra. | Explica el riesgo con las cifras de la API: casos de la semana, umbral y brote en curso. |

| Si llueve el doble en Manabí | Pregunta mal escrita |
|---|---|
| <img src="docs/figuras/chat/lluvia-manabi.png" alt="El chat simula el doble de lluvia en Manabí" width="100%"> | <img src="docs/figuras/chat/leptospirosis.png" alt="El chat entiende lepto como leptospirosis" width="100%"> |
| Usa el simulador: con el doble de lluvia el riesgo pasa de 84,9 % a 84,4 % y sigue alto. | «¿como esta la lepto esta semana?», sin tildes y abreviado: responde sobre leptospirosis. |

### Boletín PDF

| Carátula | Dengue |
|---|---|
| <img src="docs/figuras/boletin/pagina-1.png" alt="Carátula del boletín epidemiológico semanal" width="100%"> | <img src="docs/figuras/boletin/pagina-2.png" alt="Página de dengue del boletín" width="100%"> |
| Semana 48 de 2026, con las dos enfermedades en las 24 provincias. | Puntos clave, análisis redactado, mapa, casos de las últimas semanas y qué hacer en cada nivel. |

| Leptospirosis | Las 24 provincias |
|---|---|
| <img src="docs/figuras/boletin/pagina-3.png" alt="Página de leptospirosis del boletín" width="100%"> | <img src="docs/figuras/boletin/pagina-4.png" alt="Tabla de las 24 provincias y notas metodológicas" width="100%"> |
| La misma página para leptospirosis. | Casos, probabilidad y nivel de cada provincia, y las notas metodológicas. |

### Bot de Telegram

En Telegram Web:

| /start | /riesgo | /riesgo esmeraldas |
|---|---|---|
| <img src="docs/figuras/telegram/web-inicio.png" alt="Bienvenida del bot en Telegram Web" width="100%"> | <img src="docs/figuras/telegram/web-riesgo.png" alt="Provincias con más riesgo en Telegram Web" width="100%"> | <img src="docs/figuras/telegram/web-riesgo-provincia.png" alt="Riesgo de Esmeraldas en Telegram Web" width="100%"> |
| La bienvenida con los comandos. | Las provincias con más riesgo de las dos enfermedades. | El riesgo de una provincia a 2, 3 y 4 semanas. |

| /alertas | /explica guayas d | /explica guayas l |
|---|---|---|
| <img src="docs/figuras/telegram/web-alertas.png" alt="Provincias en riesgo alto en Telegram Web" width="100%"> | <img src="docs/figuras/telegram/web-explica-dengue.png" alt="Por qué Guayas tiene riesgo alto de dengue en Telegram Web" width="100%"> | <img src="docs/figuras/telegram/web-explica-lepto.png" alt="Por qué Guayas tiene riesgo bajo de leptospirosis en Telegram Web" width="100%"> |
| Las provincias en riesgo alto y por qué. | Por qué Guayas tiene riesgo alto de dengue. | Y por qué el de leptospirosis es bajo. |

En el teléfono:

| /start | /riesgo | /riesgo esmeraldas |
|---|---|---|
| <img src="docs/figuras/telegram/movil-inicio.jpg" alt="Bienvenida del bot con sus comandos" width="100%"> | <img src="docs/figuras/telegram/movil-riesgo.jpg" alt="Provincias con más riesgo de dengue y leptospirosis" width="100%"> | <img src="docs/figuras/telegram/movil-riesgo-provincia.jpg" alt="Riesgo de Esmeraldas a 2, 3 y 4 semanas" width="100%"> |
| La bienvenida con los comandos. | Las provincias con más riesgo de las dos enfermedades. | El riesgo de una provincia a 2, 3 y 4 semanas. |

| /alertas | /explica guayas d | /explica guayas l |
|---|---|---|
| <img src="docs/figuras/telegram/movil-alertas.jpg" alt="Provincias en riesgo alto y por qué" width="100%"> | <img src="docs/figuras/telegram/movil-explica-dengue.jpg" alt="Por qué Guayas tiene riesgo alto de dengue" width="100%"> | <img src="docs/figuras/telegram/movil-explica-lepto.jpg" alt="Por qué Guayas tiene riesgo bajo de leptospirosis" width="100%"> |
| Las provincias en riesgo alto y por qué. | Por qué Guayas tiene riesgo alto de dengue. | Y por qué el de leptospirosis es bajo. |

### Infraestructura

| Spark | Structured Streaming |
|---|---|
| <img src="docs/figuras/infraestructura/spark.png" alt="Máster de Spark con sus dos workers y el job de streaming" width="100%"> | <img src="docs/figuras/infraestructura/streaming.png" alt="Consulta de Structured Streaming activa" width="100%"> |
| El máster con sus dos workers y `kadi-streaming` en ejecución. | La consulta `kadi-alertas` de Structured Streaming, activa. |

| Historial de Spark | HDFS |
|---|---|
| <img src="docs/figuras/infraestructura/historial-spark.png" alt="Historial de Spark con los jobs terminados" width="100%"> | <img src="docs/figuras/infraestructura/hdfs.png" alt="Carpeta processed de HDFS" width="100%"> |
| Los jobs terminados: batch, entrenamiento, servicio y reproducción. | `/processed` en HDFS: casos semanales, canal endémico, variables y predicciones. |

| Kafka | MLflow |
|---|---|
| <img src="docs/figuras/infraestructura/kafka.png" alt="Tópicos de Kafka con sus mensajes" width="100%"> | <img src="docs/figuras/infraestructura/mlflow.png" alt="Corridas de entrenamiento registradas en MLflow" width="100%"> |
| Los cinco tópicos de KADI con sus particiones y mensajes. | Las corridas de entrenamiento del experimento `kadi-brotes`. |

---

## Nuestro logo

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/brand/kadi-logo-blanco.svg">
    <img src="docs/brand/kadi-logo-negro.svg" width="360" alt="Logo de KADI: la K tumbada junto a las letras KADI">
  </picture>
</p>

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
| Spring Boot (WebFlux, R2DBC, Kafka) | 4.2.0 | API reactiva, WebSocket y bot |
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
├── scripts/
│   ├── kadi.ps1                # Lo que ejecuta kadi.cmd en Windows
│   └── curvas.py               # Curvas ROC y PR de docs/figuras/modelo (dependencias en requirements.txt)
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
├── kadi-web/                   # React + Vite: landing y dashboard, servido con nginx (public/informe.pdf: informe final)
└── docs/
    ├── brand/                  # Logo, isotipo y letras en blanco y negro
    ├── diagramas/              # Diagramas del README
    └── figuras/                # Capturas de la app (una carpeta por parte) y curvas ROC y PR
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
