"""Descarga las gacetas del MSP (dengue y leptospirosis) publicadas en salud.gob.ec.

Recorre las páginas anuales de gacetas, guarda cada PDF en
data/raw/msp/<enfermedad>/<año>/ y escribe un manifiesto con la URL, el tamaño,
el hash y la fecha de descarga (sirve para documentar la fecha de corte).

Uso:
    python -m ingestion.msp.descargar --desde 2020 --hasta 2026
"""
import argparse
import csv
import hashlib
import re
import time
from datetime import datetime, timezone
from pathlib import Path
from urllib.parse import urljoin, urlparse

import requests

BASE = "https://www.salud.gob.ec/"
UA = {"User-Agent": "Mozilla/5.0 (KADI Sentinel EC; proyecto academico UEES)"}


def paginas(enfermedad: str, anio: int) -> list[str]:
    """Páginas donde el MSP lista las gacetas de cada año (el nombre cambió en 2024)."""
    if enfermedad == "dengue":
        return [f"gacetas-vectoriales-{anio}/"]
    if anio <= 2023:
        return [f"enfermedades-zoonoticas-{anio}/"]
    return [f"gacetas-enfermedades-zoonoticas-{anio}/"]


def enlaces_pdf(html: str, pagina: str) -> list[str]:
    urls = {urljoin(pagina, h) for h in re.findall(r'href="([^"]+\.pdf)"', html, flags=re.I)}
    # algunas entradas vienen como http://salud.gob.ec/...; se unifican a https://www.
    return sorted(u.replace("http://salud.gob.ec", "https://www.salud.gob.ec") for u in urls)


def descargar(url: str, destino: Path, sesion: requests.Session) -> bytes | None:
    for intento in range(3):
        try:
            r = sesion.get(url, headers=UA, timeout=90)
            if r.status_code == 200 and r.content[:4] == b"%PDF":
                destino.write_bytes(r.content)
                return r.content
            return None
        except requests.RequestException:
            time.sleep(2 * (intento + 1))
    return None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--desde", type=int, default=2020)
    ap.add_argument("--hasta", type=int, default=2026)
    ap.add_argument("--salida", default="data/raw/msp")
    args = ap.parse_args()

    salida = Path(args.salida)
    salida.mkdir(parents=True, exist_ok=True)
    manifiesto = salida / "manifiesto.csv"
    previos = {}
    if manifiesto.exists():
        with manifiesto.open(encoding="utf-8") as f:
            previos = {row["url"]: row for row in csv.DictReader(f)}

    sesion = requests.Session()
    filas = dict(previos)
    for enfermedad in ("dengue", "leptospirosis"):
        for anio in range(args.desde, args.hasta + 1):
            for pagina in paginas(enfermedad, anio):
                url_pagina = urljoin(BASE, pagina)
                html = sesion.get(url_pagina, headers=UA, timeout=90).text
                urls = enlaces_pdf(html, url_pagina)
                print(f"{enfermedad} {anio}: {len(urls)} PDF en {url_pagina}")
                carpeta = salida / enfermedad / str(anio)
                carpeta.mkdir(parents=True, exist_ok=True)
                for url in urls:
                    destino = carpeta / Path(urlparse(url).path).name
                    if url in previos and destino.exists():
                        continue
                    contenido = descargar(url, destino, sesion)
                    filas[url] = {
                        "url": url,
                        "enfermedad": enfermedad,
                        "anio_pagina": anio,
                        "archivo": destino.as_posix(),
                        "bytes": len(contenido) if contenido else 0,
                        "sha256": hashlib.sha256(contenido).hexdigest() if contenido else "",
                        "descargado_utc": datetime.now(timezone.utc).isoformat(timespec="seconds"),
                        "estado": "ok" if contenido else "error",
                    }

    with manifiesto.open("w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=list(next(iter(filas.values())).keys()))
        w.writeheader()
        w.writerows(filas.values())
    ok = sum(1 for r in filas.values() if r["estado"] == "ok")
    print(f"Listo: {ok} PDF descargados, {len(filas) - ok} con error. Manifiesto: {manifiesto}")


if __name__ == "__main__":
    main()
