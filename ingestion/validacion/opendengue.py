"""Descarga OpenDengue (CC BY-SA) y guarda solo los registros de Ecuador.

Sirve para validar la extracción de las gacetas: OpenDengue tiene datos por
provincia y semana hasta 2020 y nacionales por semana de 2021 a 2024.

Escribe data/raw/opendengue/opendengue_ecuador.csv

Uso:
    python -m ingestion.validacion.opendengue
"""
import csv
import io
import zipfile
from pathlib import Path

import requests

URL = "https://github.com/OpenDengue/master-repo/raw/main/data/releases/V1.3.1/Spatial_extract_V1_3_1.zip"


def main():
    destino = Path("data/raw/opendengue")
    destino.mkdir(parents=True, exist_ok=True)
    z = zipfile.ZipFile(io.BytesIO(requests.get(URL, timeout=300).content))
    nombre = z.namelist()[0]
    lector = csv.DictReader(io.TextIOWrapper(z.open(nombre), encoding="utf-8"))
    filas = [r for r in lector if r["adm_0_name"].upper() == "ECUADOR"]
    campos = ["adm_1_name", "calendar_start_date", "calendar_end_date", "Year", "dengue_total", "S_res", "T_res"]
    with (destino / "opendengue_ecuador.csv").open("w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=campos, extrasaction="ignore")
        w.writeheader()
        w.writerows(filas)
    print(f"Listo: {len(filas)} registros de Ecuador (OpenDengue V1.3.1)")


if __name__ == "__main__":
    main()
