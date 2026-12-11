"""Lluvia (CHIRPS) y agua estancada (Sentinel-1) por provincia y semana epidemiológica.

Todo el cálculo pesado ocurre en Google Earth Engine; aquí solo se arman las
consultas y se guardan los resultados (24 provincias x ~360 semanas).

Agua estancada (adaptado de la guía UN-SPIDER de mapeo de inundaciones):
  1. Imágenes Sentinel-1 GRD, modo IW, polarización VH, de los 12 días que
     terminan en el sábado de la semana (el satélite repite pasada cada 6-12 días).
  2. Mosaico por mínimo y filtro de moteado (media focal de 50 m).
  3. Agua = VH < -20 dB.
  4. Se descartan el agua permanente (JRC Global Surface Water, ocurrencia > 80 %)
     y las pendientes mayores a 5 grados (SRTM), donde el radar confunde sombra con agua.
  5. Porcentaje del área provincial clasificada como agua.

Escribe:
  - data/raw/chirps/lluvia_semanal.csv
  - data/raw/sentinel1/agua_semanal.csv

Uso (requiere `earthengine authenticate` una vez):
    python -m ingestion.satelite.gee_semanal --fuente chirps --desde 2020 --hasta 2026
    python -m ingestion.satelite.gee_semanal --fuente sentinel1 --desde 2020 --hasta 2026
"""
import argparse
import csv
import json
import os
import time
from datetime import date, timedelta
from pathlib import Path

import ee

from ingestion.comun.semanas import calendario

UMBRAL_VH_DB = -20
MAX_VERTICES = 400


def simplificar(anillo: list, maximo: int = MAX_VERTICES) -> list:
    paso = max(1, len(anillo) // maximo)
    reducido = anillo[::paso]
    if reducido[0] != reducido[-1]:
        reducido.append(reducido[0])
    return reducido


def provincias_ee() -> ee.FeatureCollection:
    """Límites de HDX simplificados (Earth Engine limita el tamaño de la petición)."""
    geo = json.loads(Path("data/raw/cartografia/ecu_adm1.geojson").read_text(encoding="utf-8"))
    feats = []
    for f in geo["features"]:
        cod = f["properties"]["adm1_pcode"][-2:]
        if not cod.isdigit() or int(cod) > 24:
            continue
        g = f["geometry"]
        polis = [g["coordinates"]] if g["type"] == "Polygon" else g["coordinates"]
        # se ignoran islotes diminutos, que no cambian el promedio provincial
        polis = sorted(polis, key=lambda p: -len(p[0]))[:25]
        geom = ee.Geometry.MultiPolygon([[simplificar(p[0])] for p in polis], None, False)
        feats.append(ee.Feature(geom, {"cod_provincia": cod}))
    return ee.FeatureCollection(feats)


def lluvia_semana(provs, ini: date, fin: date, anio: int, semana: int) -> ee.FeatureCollection:
    img = (ee.ImageCollection("UCSB-CHG/CHIRPS/DAILY")
           .filterDate(ini.isoformat(), (fin + timedelta(days=1)).isoformat())
           .sum().rename("lluvia_mm"))
    # con una sola banda, reduceRegions llama "mean" al resultado; setOutputs le da el nombre esperado
    return img.reduceRegions(provs, ee.Reducer.mean().setOutputs(["lluvia_mm"]), scale=5566).map(
        lambda f: f.set({"anio": anio, "semana": semana}).setGeometry(None))


def ultimo_dia_chirps() -> date:
    """Último día que CHIRPS tiene publicado en Earth Engine."""
    reciente = ee.ImageCollection("UCSB-CHG/CHIRPS/DAILY").filterDate(
        (date.today() - timedelta(days=365)).isoformat(), date.today().isoformat())
    return date.fromisoformat(ee.Date(reciente.aggregate_max("system:time_start")).format("YYYY-MM-dd").getInfo())


def mascara_valida() -> ee.Image:
    permanente = ee.Image("JRC/GSW1_4/GlobalSurfaceWater").select("occurrence").unmask(0).gt(80)
    pendiente = ee.Terrain.slope(ee.Image("USGS/SRTMGL1_003")).gt(5)
    return permanente.Or(pendiente).Not()


def agua_semana(provs, valida, ini: date, fin: date, anio: int, semana: int) -> ee.FeatureCollection:
    s1 = (ee.ImageCollection("COPERNICUS/S1_GRD")
          .filterBounds(provs.geometry())
          .filterDate((fin - timedelta(days=11)).isoformat(), (fin + timedelta(days=1)).isoformat())
          .filter(ee.Filter.eq("instrumentMode", "IW"))
          .filter(ee.Filter.listContains("transmitterReceiverPolarisation", "VH"))
          .select("VH"))
    vh = s1.min().focal_mean(50, "circle", "meters")
    agua = vh.lt(UMBRAL_VH_DB).And(valida).unmask(0).rename("agua")
    cubierto = vh.mask().reduce(ee.Reducer.max()).rename("cubierto").unmask(0)
    img = agua.addBands(cubierto)
    return img.reduceRegions(provs, ee.Reducer.mean(), scale=250, tileScale=4).map(
        lambda f: f.set({"anio": anio, "semana": semana, "imagenes": s1.size()}).setGeometry(None))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--fuente", choices=["chirps", "sentinel1"], required=True)
    ap.add_argument("--desde", type=int, default=2020)
    ap.add_argument("--hasta", type=int, default=2026)
    ap.add_argument("--lote", type=int, default=4, help="semanas por consulta")
    args = ap.parse_args()

    ee.Initialize(project=os.environ.get("GEE_PROJECT", "kadi-sentinel"))
    provs = provincias_ee()
    valida = mascara_valida()
    hoy = date.today()
    semanas = [s for s in calendario(args.desde, args.hasta) if date.fromisoformat(s["fin"]) < hoy]

    if args.fuente == "chirps":
        # una semana sin imágenes hace fallar el lote entero, y una incompleta daría menos lluvia de la real
        hasta = ultimo_dia_chirps()
        semanas = [s for s in semanas if date.fromisoformat(s["fin"]) <= hasta]
        destino, campos = Path("data/raw/chirps/lluvia_semanal.csv"), ["cod_provincia", "anio", "semana", "lluvia_mm"]
    else:
        destino = Path("data/raw/sentinel1/agua_semanal.csv")
        campos = ["cod_provincia", "anio", "semana", "agua_pct", "cobertura_pct", "imagenes"]
    destino.parent.mkdir(parents=True, exist_ok=True)
    hechas = set()
    if destino.exists():
        with destino.open(encoding="utf-8") as f:
            hechas = {(int(r["anio"]), int(r["semana"])) for r in csv.DictReader(f)}
    nuevo = not destino.exists()

    with destino.open("a", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=campos)
        if nuevo:
            w.writeheader()
        pendientes = [s for s in semanas if (s["anio"], s["semana"]) not in hechas]
        for i in range(0, len(pendientes), args.lote):
            lote = pendientes[i:i + args.lote]
            partes = []
            for s in lote:
                ini, fin = date.fromisoformat(s["inicio"]), date.fromisoformat(s["fin"])
                partes.append(lluvia_semana(provs, ini, fin, s["anio"], s["semana"]) if args.fuente == "chirps"
                              else agua_semana(provs, valida, ini, fin, s["anio"], s["semana"]))
            fc = ee.FeatureCollection(partes).flatten()
            for intento in range(4):
                try:
                    datos = fc.getInfo()["features"]
                    break
                except ee.EEException as exc:
                    print(f"reintento ({exc})")
                    time.sleep(20 * (intento + 1))
            else:
                print(f"se omite el lote que empieza en {lote[0]['anio']}-SE{lote[0]['semana']}")
                continue
            for feat in datos:
                p = feat["properties"]
                if args.fuente == "chirps":
                    if p.get("lluvia_mm") is None:
                        continue  # CHIRPS aún no publicado para esa semana
                    w.writerow({"cod_provincia": p["cod_provincia"], "anio": p["anio"], "semana": p["semana"],
                                "lluvia_mm": round(p["lluvia_mm"], 2)})
                else:
                    w.writerow({"cod_provincia": p["cod_provincia"], "anio": p["anio"], "semana": p["semana"],
                                "agua_pct": round(100 * (p.get("agua") or 0), 4),
                                "cobertura_pct": round(100 * (p.get("cubierto") or 0), 1),
                                "imagenes": p.get("imagenes", 0)})
            f.flush()
            print(f"{lote[-1]['anio']}-SE{lote[-1]['semana']:02d} listo")


if __name__ == "__main__":
    main()
