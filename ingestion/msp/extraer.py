"""Extrae los casos por provincia de todas las gacetas descargadas.

Lee data/raw/msp/manifiesto.csv, aplica la estrategia adecuada a cada PDF y escribe:
  - data/raw/msp/casos_por_gaceta.csv: una fila por gaceta y provincia (acumulado del año)
  - data/raw/msp/reporte_extraccion.csv: una fila por PDF con el resultado y observaciones

Uso:
    python -m ingestion.msp.extraer
"""
import csv
import re
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

from ingestion.comun.provincias import NOMBRE
from ingestion.msp.parsers import extraer, leer_pdf

RAIZ = Path("data/raw/msp")


def semana_desde_archivo(nombre: str) -> int | None:
    n = nombre.upper()
    for patron in (r"SE[-_ ]*0?1-(\d{1,2})_20\d\d", r"SE[-_ ]*(\d{1,2})", r"GACETA_(\d{1,2})", r"VECTORES[-_]?(\d{2})(?:20|_20)"):
        m = re.search(patron, n)
        if m:
            return int(m.group(1))
    return None


def procesar(fila: dict) -> tuple[dict, list[dict]]:
    archivo = fila["archivo"]
    reporte = {"archivo": archivo, "url": fila["url"], "enfermedad": fila["enfermedad"], "anio": fila["anio_pagina"]}
    try:
        r = extraer(fila["enfermedad"], leer_pdf(archivo))
    except Exception as exc:  # PDF dañado o ilegible
        reporte.update(estado="error", observaciones=f"no se pudo leer: {exc}")
        return reporte, []
    if not r or not r.filas:
        reporte.update(estado="sin_tabla", observaciones="no se encontró tabla por provincia")
        return reporte, []

    sem_archivo = semana_desde_archivo(Path(archivo).name)
    if sem_archivo and not 1 <= sem_archivo <= 53:
        sem_archivo = None  # nombres con errores de tipeo, por ejemplo "SE-81" en lugar de "SE-18"
    semana = r.semana_dato
    if semana is None or not 1 <= semana <= 53 or (sem_archivo and abs(semana - sem_archivo) > 2):
        semana = sem_archivo or r.semana_gaceta
    anio = int(fila["anio_pagina"])
    obs = []
    if r.anio and r.anio != anio:
        obs.append(f"el texto menciona {r.anio}")
    tipo = next(iter(r.filas.values())).tipo
    total = sum(f.total for f in r.filas.values())
    reporte.update(
        estado="ok", estrategia=r.estrategia, pagina=r.pagina, semana=semana, provincias=len(r.filas),
        tipo_valor=tipo, suma=round(total, 2), total_texto=r.total_nacional_texto or "",
        fecha_corte=r.fecha_corte or "", observaciones="; ".join(obs + r.observaciones),
    )
    filas = [
        {
            "enfermedad": fila["enfermedad"], "anio": anio, "semana": semana,
            "cod_provincia": cod, "provincia": NOMBRE[cod], "valor": f.total, "tipo_valor": f.tipo,
            "archivo": Path(archivo).name, "url": fila["url"], "fecha_corte": r.fecha_corte or "",
            "estrategia": r.estrategia,
        }
        for cod, f in sorted(r.filas.items())
    ]
    return reporte, filas


def main():
    with (RAIZ / "manifiesto.csv").open(encoding="utf-8") as f:
        pendientes = [r for r in csv.DictReader(f) if r["estado"] == "ok"]
    reportes, casos = [], []
    with ProcessPoolExecutor(max_workers=4) as pool:
        for i, (rep, filas) in enumerate(pool.map(procesar, pendientes, chunksize=4), 1):
            reportes.append(rep)
            casos.extend(filas)
            if i % 50 == 0:
                print(f"{i}/{len(pendientes)} PDF procesados")

    campos_rep = ["archivo", "url", "enfermedad", "anio", "semana", "estado", "estrategia", "pagina",
                  "provincias", "tipo_valor", "suma", "total_texto", "fecha_corte", "observaciones"]
    with (RAIZ / "reporte_extraccion.csv").open("w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=campos_rep, extrasaction="ignore")
        w.writeheader()
        w.writerows(sorted(reportes, key=lambda r: (r["enfermedad"], str(r["anio"]), str(r.get("semana", "")))))
    with (RAIZ / "casos_por_gaceta.csv").open("w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=list(casos[0].keys()))
        w.writeheader()
        w.writerows(casos)
    ok = sum(1 for r in reportes if r["estado"] == "ok")
    print(f"Listo: {ok}/{len(reportes)} gacetas con tabla; {len(casos)} filas en casos_por_gaceta.csv")


if __name__ == "__main__":
    main()
