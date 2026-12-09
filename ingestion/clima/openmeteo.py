"""Clima diario por provincia desde Open-Meteo Historical Weather API (reanálisis ERA5).

Para cada provincia se consulta el centroide calculado en ingestion.cartografia
y se guardan temperatura media, humedad relativa media y precipitación diaria.

Escribe data/raw/openmeteo/clima_diario.csv

Uso:
    python -m ingestion.clima.openmeteo --desde 2019-12-01 --hasta 2026-12-01
"""
import argparse
import csv
import time
from datetime import date, timedelta
from pathlib import Path

import requests

URL = "https://archive-api.open-meteo.com/v1/archive"
VARIABLES = ["temperature_2m_mean", "relative_humidity_2m_mean", "precipitation_sum"]


def consultar(lat: list[float], lon: list[float], desde: str, hasta: str) -> list[dict]:
    params = {
        "latitude": ",".join(f"{x:.4f}" for x in lat),
        "longitude": ",".join(f"{x:.4f}" for x in lon),
        "start_date": desde,
        "end_date": hasta,
        "daily": ",".join(VARIABLES),
        "timezone": "America/Guayaquil",
    }
    for intento in range(5):
        r = requests.get(URL, params=params, timeout=180)
        if r.status_code == 200:
            datos = r.json()
            return datos if isinstance(datos, list) else [datos]
        if r.status_code == 429:  # límite de la API gratuita
            time.sleep(60 * (intento + 1))
            continue
        r.raise_for_status()
    raise RuntimeError("Open-Meteo no respondió después de varios intentos")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--desde", default="2019-12-01")
    ap.add_argument("--hasta", default=(date.today() - timedelta(days=7)).isoformat())
    args = ap.parse_args()

    with open("data/raw/poblacion/provincias.csv", encoding="utf-8") as f:
        provincias = list(csv.DictReader(f))

    salida = Path("data/raw/openmeteo")
    salida.mkdir(parents=True, exist_ok=True)
    filas = []
    # por año y en grupos de 8 provincias para no exceder el tamaño de petición
    anios = range(int(args.desde[:4]), int(args.hasta[:4]) + 1)
    for anio in anios:
        d = max(args.desde, f"{anio}-01-01")
        h = min(args.hasta, f"{anio}-12-31")
        for i in range(0, len(provincias), 8):
            grupo = provincias[i:i + 8]
            respuesta = consultar([float(p["lat_centroide"]) for p in grupo],
                                  [float(p["lon_centroide"]) for p in grupo], d, h)
            for prov, datos in zip(grupo, respuesta):
                diario = datos["daily"]
                for j, fecha in enumerate(diario["time"]):
                    filas.append({
                        "cod_provincia": prov["cod_provincia"],
                        "fecha": fecha,
                        "temp_media_c": diario["temperature_2m_mean"][j],
                        "humedad_media_pct": diario["relative_humidity_2m_mean"][j],
                        "precipitacion_mm": diario["precipitation_sum"][j],
                    })
            print(f"{anio}: provincias {i + 1}-{i + len(grupo)} listas")
            time.sleep(2)

    with (salida / "clima_diario.csv").open("w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=list(filas[0].keys()))
        w.writeheader()
        w.writerows(filas)
    print(f"Listo: {len(filas)} registros diarios ({args.desde} a {args.hasta})")


if __name__ == "__main__":
    main()
