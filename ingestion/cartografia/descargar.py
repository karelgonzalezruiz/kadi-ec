"""Límites provinciales (HDX COD-AB) y población por provincia (HDX COD-PS).

Escribe:
  - data/raw/cartografia/ecu_adm1.geojson: límites provinciales tal como vienen de HDX
  - data/raw/poblacion/ecu_admpop_adm1_2020.csv: población por provincia (COD-PS)
  - data/raw/poblacion/provincias.csv: código, área (km²), centroide, población y densidad

Uso:
    python -m ingestion.cartografia.descargar
"""
import csv
import io
import json
import math
import zipfile
from pathlib import Path

import requests

from ingestion.comun.provincias import NOMBRE

URL_LIMITES = ("https://data.humdata.org/dataset/ab3c7592-3b0c-41cd-999a-2919a6b243f2/resource/"
               "cebeb2be-8933-4339-9364-e1c0ecb98dc8/download/ecu_admin_boundaries.geojson.zip")
URL_POBLACION = ("https://data.humdata.org/dataset/538a4523-8d2f-4875-b2c6-e7ba2b85fcd8/resource/"
                 "35aadfff-a5c2-4de2-8c70-2202b7d96828/download/ecu_admpop_adm1_2020.csv")
RADIO_TIERRA_KM = 6371.0088


def area_anillo_km2(anillo: list[list[float]]) -> float:
    """Área geodésica aproximada de un anillo lon/lat (Chamberlain y Duquette, 2007)."""
    total = 0.0
    for (lon1, lat1), (lon2, lat2) in zip(anillo, anillo[1:] + anillo[:1]):
        total += math.radians(lon2 - lon1) * (2 + math.sin(math.radians(lat1)) + math.sin(math.radians(lat2)))
    return abs(total) * RADIO_TIERRA_KM ** 2 / 2


def poligonos(geom: dict) -> list[list[list[list[float]]]]:
    return [geom["coordinates"]] if geom["type"] == "Polygon" else geom["coordinates"]


def area_km2(geom: dict) -> float:
    return sum(area_anillo_km2(p[0]) - sum(area_anillo_km2(h) for h in p[1:]) for p in poligonos(geom))


def centroide(geom: dict) -> tuple[float, float]:
    """Centroide del polígono más grande (para islas y provincias con varias partes)."""
    mayor = max(poligonos(geom), key=lambda p: area_anillo_km2(p[0]))[0]
    a = cx = cy = 0.0
    for (x1, y1), (x2, y2) in zip(mayor, mayor[1:] + mayor[:1]):
        cruz = x1 * y2 - x2 * y1
        a += cruz
        cx += (x1 + x2) * cruz
        cy += (y1 + y2) * cruz
    a /= 2
    return cy / (6 * a), cx / (6 * a)


def main():
    carto = Path("data/raw/cartografia")
    pobl = Path("data/raw/poblacion")
    carto.mkdir(parents=True, exist_ok=True)
    pobl.mkdir(parents=True, exist_ok=True)

    z = zipfile.ZipFile(io.BytesIO(requests.get(URL_LIMITES, timeout=180).content))
    nombre_adm1 = next(n for n in z.namelist() if n.lower().endswith("admin1.geojson"))
    geo = json.loads(z.read(nombre_adm1))
    (carto / "ecu_adm1.geojson").write_text(json.dumps(geo), encoding="utf-8")

    texto_pob = requests.get(URL_POBLACION, timeout=120).content.decode("utf-8-sig")
    (pobl / "ecu_admpop_adm1_2020.csv").write_text(texto_pob, encoding="utf-8")
    filas_pob = list(csv.DictReader(io.StringIO(texto_pob)))
    col_total = next(c for c in filas_pob[0] if c.upper() in ("T_TL", "TOTAL", "POP"))
    poblacion = {f["ADM1_PCODE"][-2:]: int(float(f[col_total])) for f in filas_pob}

    salida = []
    for feat in geo["features"]:
        prop = feat["properties"]
        cod = prop["adm1_pcode"][-2:] if "adm1_pcode" in prop else prop["ADM1_PCODE"][-2:]
        if cod not in NOMBRE:
            continue  # zonas no delimitadas
        a = area_km2(feat["geometry"])
        lat, lon = centroide(feat["geometry"])
        p = poblacion.get(cod)
        salida.append({
            "cod_provincia": cod, "provincia": NOMBRE[cod], "area_km2": round(a, 1),
            "lat_centroide": round(lat, 4), "lon_centroide": round(lon, 4),
            "poblacion_2020": p, "densidad_hab_km2": round(p / a, 2) if p else None,
        })
    salida.sort(key=lambda r: r["cod_provincia"])
    with (pobl / "provincias.csv").open("w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=list(salida[0].keys()))
        w.writeheader()
        w.writerows(salida)
    print(f"Listo: {len(salida)} provincias, población total {sum(r['poblacion_2020'] or 0 for r in salida):,}")


if __name__ == "__main__":
    main()
