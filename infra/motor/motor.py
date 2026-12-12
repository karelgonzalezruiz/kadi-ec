"""Motor de KADI: deja el sistema funcionando sin pasos manuales.

Al encender revisa qué falta y hace solo eso, en orden:

  1. ingesta      data/raw        gacetas del MSP, clima, población, cartografía (y satélite, con Earth Engine)
  2. carga        HDFS /raw       copia de data/raw
  3. batch        HDFS /processed limpieza, integración y variables
  4. modelo       HDFS /models    entrenamiento
  5. servicio     PostgreSQL      lo que consulta la API
  6. streaming    Kafka           queda encendido; publica las semanas que aún no tienen alertas

Con todo hecho, pasa directo al streaming. Subcomandos (los usa kadi.cmd / kadi.sh):

  motor.py                                        lo anterior
  motor.py actualizar                             baja datos nuevos, reentrena y publica
  motor.py reproducir [desde] [hasta] [segundos]  envía semanas pasadas por Kafka (2026-30 2026-48 5)
"""
from __future__ import annotations

import os
import signal
import subprocess
import sys
import threading
import time
from pathlib import Path

import psycopg
import requests

HDFS = os.environ.get("KADI_HDFS", "hdfs://namenode:8020").rstrip("/")
CLAVE = os.environ.get("POSTGRES_PASSWORD", "kadi")
USUARIO = os.environ.get("POSTGRES_USER", "kadi")
BASE = os.environ.get("KADI_BD", "kadi")
MLFLOW = os.environ.get("MLFLOW_URL", "http://mlflow:5000")
SEMANAS_INICIALES = int(os.environ.get("KADI_SEMANAS_INICIALES", "6"))

RAIZ = Path("/opt/kadi")
RAW = RAIZ / "data" / "raw"
ESTADO = Path("/tmp/kadi-estado")
SPARK = "/opt/spark/bin/"
CARPETAS = ["msp", "chirps", "openmeteo", "sentinel1", "poblacion", "cartografia", "opendengue"]
CHECKPOINT = "/checkpoints/streaming"
# Lo último que escribe cada job: si está, terminó. Se borra antes de correrlo de nuevo.
BATCH_LISTO = "/processed/validacion_opendengue"
MODELO_LISTO = ["/models/ajustes_csv", "/processed/predicciones"]

procesos: list[subprocess.Popen] = []


def decir(texto: str) -> None:
    print(f"[kadi] {texto}", flush=True)


def estado(texto: str) -> None:
    """Lo que está haciendo, en una frase: lo muestran `kadi estado` y el healthcheck."""
    ESTADO.write_text(texto, encoding="utf-8")
    decir(texto)


def correr(*orden: str) -> None:
    proceso = subprocess.Popen(orden, cwd=RAIZ)
    procesos.append(proceso)
    codigo = proceso.wait()
    procesos.remove(proceso)
    if codigo != 0:
        raise RuntimeError(f"falló ({codigo}): {' '.join(orden[:4])}")


def submit(clase: str, jar: str, *args: str, conf: dict[str, str] | None = None, jars: str = "",
           master: str = "") -> list[str]:
    orden = [SPARK + "spark-submit", "--class", clase]
    if master:
        orden += ["--master", master]
    if jars:
        orden += ["--jars", jars]
    for clave, valor in (conf or {}).items():
        orden += ["--conf", f"{clave}={valor}"]
    return orden + [f"/opt/kadi/jobs/{jar}", *args]


# ---------------------------------------------------------------- HDFS (por WebHDFS, sin abrir otra JVM)

def webhdfs(ruta: str, op: str, metodo: str = "GET", **parametros: str) -> dict | None:
    nodo, _, base = HDFS.removeprefix("hdfs://").partition("/")
    anfitrion = nodo.split(":")[0]
    completa = "/" + "/".join(p for p in (base, ruta.strip("/")) if p)
    r = requests.request(metodo, f"http://{anfitrion}:9870/webhdfs/v1{completa}",
                         params={"op": op, "user.name": "root", **parametros}, timeout=30)
    if r.status_code == 404:
        return None
    r.raise_for_status()
    return r.json()


def en_hdfs(ruta: str) -> bool:
    return webhdfs(ruta, "GETFILESTATUS") is not None


def modificado(ruta: str) -> float:
    e = webhdfs(ruta, "GETFILESTATUS")
    return e["FileStatus"]["modificationTime"] / 1000 if e else 0.0


# ---------------------------------------------------------------- PostgreSQL

def consultar(sql: str) -> list[tuple]:
    """Filas de la consulta; vacío si la tabla todavía no existe."""
    with psycopg.connect(host="postgres", dbname=BASE, user=USUARIO, password=CLAVE, connect_timeout=10) as c:
        try:
            return c.execute(sql).fetchall()
        except psycopg.errors.UndefinedTable:
            return []


# ---------------------------------------------------------------- etapas

def ingesta(todo: bool = False) -> bool:
    """Corre los pasos cuyo resultado falta (o todos). Devuelve si cambió algo."""
    earthengine = Path.home().joinpath(".config/earthengine/credentials").exists()
    pasos = [
        ("descargando las gacetas del MSP (15 a 30 min)", "msp/manifiesto.csv", ["ingestion.msp.descargar"]),
        ("leyendo las gacetas (15 a 25 min)", "msp/casos_por_gaceta.csv", ["ingestion.msp.extraer"]),
        ("cartografía y población", "poblacion/provincias.csv", ["ingestion.cartografia.descargar"]),
        ("calendario epidemiológico", "calendario_semanas.csv", ["ingestion.comun.semanas"]),
        ("clima (Open-Meteo)", "openmeteo/clima_diario.csv", ["ingestion.clima.openmeteo"]),
        ("OpenDengue", "opendengue/opendengue_ecuador.csv", ["ingestion.validacion.opendengue"]),
        ("calidad de la extracción", "msp/calidad_extraccion.md", ["ingestion.validacion.reporte_msp"]),
    ]
    satelite = [
        ("lluvia (CHIRPS, Earth Engine)", "chirps/lluvia_semanal.csv",
         ["ingestion.satelite.gee_semanal", "--fuente", "chirps"]),
        ("lluvia reciente (CHIRPS, UCSB)", "chirps/lluvia_reciente.csv", ["ingestion.satelite.chirps_ucsb"]),
        ("agua estancada (Sentinel-1, Earth Engine)", "sentinel1/agua_semanal.csv",
         ["ingestion.satelite.gee_semanal", "--fuente", "sentinel1"]),
    ]
    if earthengine:
        pasos += satelite
    elif todo and (RAW / "chirps/lluvia_semanal.csv").exists():
        pasos.append(satelite[1])   # UCSB no pide cuenta
    cambio = False
    for titulo, salida, modulo in pasos:
        if todo or not (RAW / salida).exists():
            estado(f"Ingesta: {titulo}")
            correr(sys.executable, "-m", *modulo)
            cambio = True
    return cambio


def cargar() -> None:
    estado("Copiando los datos a HDFS")
    # La carpeta se reemplaza entera; el calendario va al final y sirve de marca de carga completa
    webhdfs("/raw/calendario_semanas.csv", "DELETE", "DELETE")
    webhdfs("/raw", "MKDIRS", "PUT")
    carpetas = [c for c in CARPETAS if (RAW / c).is_dir()]
    for c in carpetas:
        webhdfs(f"/raw/{c}", "DELETE", "DELETE", recursive="true")
    fs = [SPARK + "spark-class", "org.apache.hadoop.fs.FsShell", "-put", "-t", "8"]
    correr(*fs, *[str(RAW / c) for c in carpetas], f"{HDFS}/raw/")
    correr(*fs, str(RAW / "calendario_semanas.csv"), f"{HDFS}/raw/")


def batch() -> None:
    estado("Preparando los datos con Spark (unos 3 min)")
    webhdfs(BATCH_LISTO, "DELETE", "DELETE", recursive="true")
    correr(*submit("ec.kadi.batch.BatchApp", "kadi-batch.jar", "--raw", f"{HDFS}/raw",
                   "--processed", f"{HDFS}/processed", conf={"spark.executor.memory": "2g"}))


def modelo() -> None:
    estado("Entrenando los modelos (unos 25 min)")
    for ruta in MODELO_LISTO:
        webhdfs(ruta, "DELETE", "DELETE", recursive="true")
    correr(*submit("ec.kadi.ml.MlApp", "kadi-ml.jar", "--processed", f"{HDFS}/processed",
                   "--models", f"{HDFS}/models", "--mlflow", MLFLOW,
                   conf={"spark.executor.memory": "2g", "spark.driver.memory": "2g"}))


def servicio() -> None:
    estado("Publicando los resultados en PostgreSQL")
    correr(*submit("ec.kadi.serving.ServicioApp", "kadi-serving.jar", "--raw", f"{HDFS}/raw",
                   "--processed", f"{HDFS}/processed", "--models", f"{HDFS}/models",
                   "--jdbc", f"jdbc:postgresql://postgres:5432/{BASE}", "--usuario", USUARIO, "--clave", CLAVE,
                   conf={"spark.executor.memory": "1g", "spark.driver.memory": "1g"}))


def poner_al_dia() -> None:
    """Cada etapa corre si falta su resultado o si la anterior acaba de cambiar."""
    cambio = False
    if not en_hdfs("/raw/calendario_semanas.csv"):
        ingesta()
        cargar()
        cambio = True
    if cambio or not en_hdfs(f"{BATCH_LISTO}/_SUCCESS"):
        batch()
        cambio = True
    if cambio or not all(en_hdfs(r) for r in MODELO_LISTO):
        modelo()
        cambio = True
    if cambio or not consultar("SELECT 1 FROM variables_semana LIMIT 1") or not consultar("SELECT 1 FROM prediccion LIMIT 1"):
        servicio()


# ---------------------------------------------------------------- streaming

def semanas_pendientes() -> tuple[str, str] | None:
    """Rango de semanas que todavía no pasaron por el streaming con los modelos actuales."""
    semanas = [f"{a}-{s}" for a, s in consultar(
        "SELECT DISTINCT anio, semana FROM prediccion ORDER BY anio DESC, semana DESC LIMIT 60")]
    if not semanas:
        return None
    ultimas = {e: f"{m // 100}-{m % 100}" for e, m in consultar(
        "SELECT enfermedad, max(anio * 100 + semana) FROM prediccion GROUP BY enfermedad")}
    alertas = {e: (f"{m // 100}-{m % 100}", t) for e, m, t in consultar(
        "SELECT enfermedad, max(anio * 100 + semana), extract(epoch FROM max(recibida)) FROM alerta GROUP BY enfermedad")}
    desde = -1   # posición en `semanas`, de la más nueva (0) a la más vieja
    for enfermedad, ultima in ultimas.items():
        if enfermedad not in alertas:
            desde = max(desde, SEMANAS_INICIALES - 1)
            continue
        vista, recibida = alertas[enfermedad]
        if vista != ultima and vista in semanas:
            desde = max(desde, semanas.index(vista) - 1)
        elif float(recibida) < modificado("/models/elegidos"):
            desde = max(desde, semanas.index(ultima))   # modelos nuevos: se recalcula la última semana
    return (semanas[min(desde, len(semanas) - 1)], semanas[0]) if desde >= 0 else None


def reproducir(desde: str, hasta: str, segundos: str) -> None:
    decir(f"Enviando por Kafka las semanas {desde} a {hasta}")
    correr(*submit("ec.kadi.producers.ReplayApp", "kadi-producers.jar", "--processed", f"{HDFS}/processed",
                   "--desde", desde, "--hasta", hasta, "--segundos", segundos, master="local[2]"))


def streaming() -> int:
    estado("Encendiendo el streaming")
    conector = ",".join(str(j) for j in sorted(Path("/opt/kadi/conector").glob("*.jar")))
    proceso = subprocess.Popen(
        submit("ec.kadi.streaming.StreamingApp", "kadi-streaming.jar", "--processed", f"{HDFS}/processed",
               "--models", f"{HDFS}/models", "--checkpoint", f"{HDFS}{CHECKPOINT}", jars=conector,
               conf={"spark.executor.memory": "1g", "spark.cores.max": "2", "spark.executor.cores": "2"}),
        stdout=subprocess.PIPE, text=True, encoding="utf-8")
    procesos.append(proceso)
    escuchando = threading.Event()

    def copiar() -> None:
        for linea in proceso.stdout:
            print(linea, end="", flush=True)
            if "escuchando Kafka" in linea:
                escuchando.set()

    threading.Thread(target=copiar, daemon=True).start()
    while proceso.poll() is None and not escuchando.wait(0.5):
        pass
    # El primer lote fija desde dónde lee: antes de eso, lo que se envíe se perdería
    while proceso.poll() is None and not en_hdfs(f"{CHECKPOINT}/offsets/0"):
        time.sleep(0.5)
    if proceso.poll() is None:
        pendientes = semanas_pendientes()
        if pendientes:
            estado("Streaming encendido; publicando las alertas pendientes")
            reproducir(*pendientes, "6")
        estado("Listo: streaming encendido")
    return proceso.wait()


# ---------------------------------------------------------------- entrada

def apagar(*_: object) -> None:
    for p in procesos:
        p.terminate()
    for p in procesos:
        try:
            p.wait(8)
        except subprocess.TimeoutExpired:
            p.kill()
    os._exit(0)


def main() -> int:
    signal.signal(signal.SIGTERM, apagar)
    signal.signal(signal.SIGINT, apagar)
    orden, *args = sys.argv[1:] or ["encender"]
    try:
        if orden == "encender":
            poner_al_dia()
            return streaming()
        if orden == "actualizar":
            ingesta(todo=True)
            cargar()
            batch()
            modelo()
            servicio()
            estado("Datos y modelos al día")
            return 0
        if orden == "reproducir":
            desde, hasta, segundos = (args + ["2025-1", "2099-53", "5"][len(args):])[:3]
            reproducir(desde, hasta, segundos)
            return 0
    except Exception as e:   # noqa: BLE001 (se informa y Docker lo reintenta)
        estado(f"Se detuvo: {e}")
        time.sleep(10)
        return 1
    print(__doc__)
    return 2


if __name__ == "__main__":
    sys.exit(main())
