"""Calendario de semanas epidemiológicas (SE) usado por el MSP.

La semana va de domingo a sábado. La SE 1 de un año es la primera semana que
tiene al menos cuatro días en enero, así que puede empezar a fines de diciembre
del año anterior. Algunos años tienen 53 semanas (por ejemplo, 2020 y 2025).
"""
from datetime import date, timedelta


def inicio_se1(anio: int) -> date:
    cuatro_enero = date(anio, 1, 4)
    return cuatro_enero - timedelta(days=(cuatro_enero.weekday() + 1) % 7)


def semanas_del_anio(anio: int) -> int:
    return (inicio_se1(anio + 1) - inicio_se1(anio)).days // 7


def rango(anio: int, semana: int) -> tuple[date, date]:
    """Primer (domingo) y último (sábado) día de la semana epidemiológica."""
    ini = inicio_se1(anio) + timedelta(weeks=semana - 1)
    return ini, ini + timedelta(days=6)


def semana_de(fecha: date) -> tuple[int, int]:
    anio = fecha.year + 1 if fecha >= inicio_se1(fecha.year + 1) else fecha.year
    if fecha < inicio_se1(anio):
        anio -= 1
    return anio, (fecha - inicio_se1(anio)).days // 7 + 1


def calendario(desde: int, hasta: int) -> list[dict]:
    filas = []
    for anio in range(desde, hasta + 1):
        for se in range(1, semanas_del_anio(anio) + 1):
            ini, fin = rango(anio, se)
            filas.append({"anio": anio, "semana": se, "inicio": ini.isoformat(), "fin": fin.isoformat()})
    return filas


if __name__ == "__main__":
    import csv
    import sys
    from pathlib import Path

    destino = Path("data/raw/calendario_semanas.csv")
    destino.parent.mkdir(parents=True, exist_ok=True)
    filas = calendario(2019, 2026)
    with destino.open("w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=list(filas[0].keys()))
        w.writeheader()
        w.writerows(filas)
    print(f"{len(filas)} semanas escritas en {destino}", file=sys.stderr)
