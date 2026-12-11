"""Lluvia reciente de CHIRPS, directo de UCSB.

La copia de Earth Engine llega con más de un mes de retraso. Este script completa las
semanas que faltan en data/raw/chirps/lluvia_semanal.csv con los archivos diarios de
UCSB: el definitivo si ya salió y, si no, el preliminar.

Escribe data/raw/chirps/lluvia_reciente.csv, que se rehace en cada corrida para que los
días preliminares se reemplacen cuando salga el definitivo.

Uso:
    python -m ingestion.satelite.chirps_ucsb
    python -m ingestion.satelite.chirps_ucsb --comprobar   # compara con Earth Engine las últimas 2 semanas
"""
import argparse
import csv
import gzip
import io
import json
import time
from datetime import date, timedelta
from pathlib import Path

import numpy as np
import requests
from PIL import Image, ImageDraw

from ingestion.comun.semanas import calendario

BASE = "https://data.chc.ucsb.edu/products/CHIRPS/v2.0"
RUTAS = {
    "definitivo": "global_daily/tifs/p05/{a}/chirps-v2.0.{a}.{m:02d}.{d:02d}.tif.gz",
    "preliminar": "prelim/global_daily/tifs/p05/{a}/chirps-v2.0.{a}.{m:02d}.{d:02d}.tif.gz",
}
SEMANAL = Path("data/raw/chirps/lluvia_semanal.csv")
RECIENTE = Path("data/raw/chirps/lluvia_reciente.csv")

# La cuadrícula mundial empieza en 180° O, 50° N; de ella solo se usa Ecuador con Galápagos
PIXEL = 0.05
OESTE, NORTE, ESTE, SUR = -92.5, 2.0, -75.0, -5.5
COL, FILA = round((OESTE + 180) / PIXEL), round((50 - NORTE) / PIXEL)
ANCHO, ALTO = round((ESTE - OESTE) / PIXEL), round((NORTE - SUR) / PIXEL)
SUBDIVISION = 10  # cada píxel se parte en 10 x 10 para pesar los que caen en el borde

INTENTOS = 6
PAUSA = 2  # segundos entre descargas: UCSB responde 429 si se le piden muchas seguidas


def bajar(url: str) -> requests.Response:
    for intento in range(1, INTENTOS + 1):
        time.sleep(PAUSA)
        espera = 30 * intento
        try:
            r = requests.get(url, timeout=120)
            if r.status_code != 429:
                return r
            pedida = r.headers.get("Retry-After", "")
            espera = max(espera, int(pedida)) if pedida.isdigit() else espera
            print(f"UCSB pide esperar {espera} s", flush=True)
        except requests.RequestException as e:
            print(f"Falló la descarga ({type(e).__name__}); se reintenta en {espera} s", flush=True)
        if intento < INTENTOS:
            time.sleep(espera)
    raise SystemExit(f"UCSB no respondió después de {INTENTOS} intentos: {url}")


def lluvia_dia(dia: date):
    """Lluvia del día en Ecuador (mm) y si es definitiva o preliminar; nulo si UCSB no la publica aún."""
    for tipo, ruta in RUTAS.items():
        r = bajar(f"{BASE}/{ruta.format(a=dia.year, m=dia.month, d=dia.day)}")
        if r.status_code == 404:
            continue
        r.raise_for_status()
        with Image.open(io.BytesIO(gzip.decompress(r.content))) as img:
            mm = np.array(img.crop((COL, FILA, COL + ANCHO, FILA + ALTO)), dtype=float)
        return np.where(mm < 0, np.nan, mm), tipo
    return None


def pesos() -> dict[str, np.ndarray]:
    """Qué parte de cada píxel pertenece a cada provincia (de 0 a 1)."""
    geo = json.loads(Path("data/raw/cartografia/ecu_adm1.geojson").read_text(encoding="utf-8"))
    mascaras = {}
    for f in geo["features"]:
        cod = f["properties"]["adm1_pcode"][-2:]
        if not cod.isdigit() or int(cod) > 24:
            continue
        g = f["geometry"]
        polis = [g["coordinates"]] if g["type"] == "Polygon" else g["coordinates"]
        lienzo = Image.new("L", (ANCHO * SUBDIVISION, ALTO * SUBDIVISION))
        dibujo = ImageDraw.Draw(lienzo)
        for poli in polis:
            dibujo.polygon([((p[0] - OESTE) / PIXEL * SUBDIVISION, (NORTE - p[1]) / PIXEL * SUBDIVISION)
                            for p in poli[0]], fill=1)
        fino = np.array(lienzo, dtype=float).reshape(ALTO, SUBDIVISION, ANCHO, SUBDIVISION)
        mascaras[cod] = fino.mean(axis=(1, 3))
    return mascaras


def lluvia_semana(inicio: date, mascaras: dict[str, np.ndarray]):
    """Lluvia de la semana por provincia y tipos de archivo usados; nulo si falta algún día."""
    dias = []
    for i in range(7):
        dia = lluvia_dia(inicio + timedelta(days=i))
        if dia is None:
            return None
        dias.append(dia)
    total = sum(d[0] for d in dias)
    valido = ~np.isnan(total)
    total = np.where(valido, total, 0)
    mm = {cod: float((total * w).sum() / (valido * w).sum()) for cod, w in mascaras.items()}
    return mm, sorted({d[1] for d in dias})


def comprobar(semanas: list[dict], conocidas: dict, mascaras: dict):
    for s in semanas:
        mm, tipos = lluvia_semana(date.fromisoformat(s["inicio"]), mascaras)
        gee = {c: conocidas[(s["anio"], s["semana"], c)] for c in mm}
        peor = max(mm, key=lambda c: abs(mm[c] - gee[c]))
        print(f"{s['anio']}-SE{s['semana']:02d} ({', '.join(tipos)}): UCSB {np.mean(list(mm.values())):.2f} mm, "
              f"Earth Engine {np.mean(list(gee.values())):.2f} mm; "
              f"mayor diferencia en la provincia {peor}: {mm[peor]:.2f} y {gee[peor]:.2f}")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--comprobar", action="store_true", help="compara con Earth Engine y no guarda nada")
    args = ap.parse_args()

    if not SEMANAL.exists():
        raise SystemExit(f"Falta {SEMANAL}: corra primero ingestion.satelite.gee_semanal --fuente chirps")
    with SEMANAL.open(encoding="utf-8") as f:
        conocidas = {(int(r["anio"]), int(r["semana"]), r["cod_provincia"]): float(r["lluvia_mm"])
                     for r in csv.DictReader(f)}
    hechas = sorted({(a, s) for a, s, _ in conocidas})
    hoy = date.today()
    semanas = [s for s in calendario(hechas[0][0], hoy.year + 1) if date.fromisoformat(s["fin"]) < hoy]
    mascaras = pesos()

    if args.comprobar:
        comprobar([s for s in semanas if (s["anio"], s["semana"]) in hechas[-2:]], conocidas, mascaras)
        return

    filas = []
    for s in semanas:
        if (s["anio"], s["semana"]) in hechas:
            continue
        resultado = lluvia_semana(date.fromisoformat(s["inicio"]), mascaras)
        if resultado is None:
            print(f"{s['anio']}-SE{s['semana']:02d}: UCSB todavía no la publica completa")
            continue
        mm, tipos = resultado
        filas += [{"cod_provincia": c, "anio": s["anio"], "semana": s["semana"], "lluvia_mm": round(mm[c], 2)}
                  for c in sorted(mm)]
        print(f"{s['anio']}-SE{s['semana']:02d} lista ({', '.join(tipos)})", flush=True)

    with RECIENTE.open("w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=["cod_provincia", "anio", "semana", "lluvia_mm"])
        w.writeheader()
        w.writerows(filas)
    print(f"{len(filas)} filas escritas en {RECIENTE}")


if __name__ == "__main__":
    main()
