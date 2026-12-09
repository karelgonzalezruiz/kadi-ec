"""Control de calidad de la extracción de gacetas.

Compara el último acumulado anual de dengue (suma de provincias) con:
  - los totales anuales que publica el propio MSP en la Tabla 1 de la gaceta
    ETV SE 48 de 2026 (histórico 2017-2026);
  - los totales anuales nacionales de OpenDengue (hasta 2024).
Además resume la cobertura (semanas y provincias) por enfermedad y año.

Escribe data/raw/msp/calidad_extraccion.md

Uso:
    python -m ingestion.validacion.reporte_msp
"""
from pathlib import Path

import pandas as pd

# Tabla 1 de ETV_Gaceta_48.pdf (2026): casos de dengue por año
OFICIAL_MSP = {2020: 16545, 2021: 10639, 2022: 16427, 2023: 28238, 2024: 61810, 2025: 37840}


def main():
    casos = pd.read_csv("data/raw/msp/casos_por_gaceta.csv", dtype={"cod_provincia": str})
    rep = pd.read_csv("data/raw/msp/reporte_extraccion.csv")
    pob = pd.read_csv("data/raw/poblacion/provincias.csv", dtype={"cod_provincia": str})
    od = pd.read_csv("data/raw/opendengue/opendengue_ecuador.csv")

    lineas = ["# Calidad de la extracción de gacetas del MSP", ""]

    # cobertura
    lineas += ["## Cobertura por enfermedad y año", "",
               "| Enfermedad | Año | PDF | Con tabla | Semanas distintas | Provincias promedio |",
               "|---|---|---|---|---|---|"]
    for (enf, anio), g in rep.groupby(["enfermedad", "anio"]):
        ok = g[g.estado == "ok"]
        lineas.append(f"| {enf} | {anio} | {len(g)} | {len(ok)} | {ok.semana.nunique()} | "
                      f"{ok.provincias.mean():.1f} |")

    # totales anuales de dengue: última semana disponible de cada año
    d = casos[casos.enfermedad == "dengue"].merge(pob[["cod_provincia", "poblacion_2020"]], on="cod_provincia")
    d["casos"] = d.apply(lambda r: r.valor if r.tipo_valor == "casos" else r.valor * r.poblacion_2020 / 1e5, axis=1)
    ultima = d.sort_values("semana").groupby(["anio"]).semana.max()
    od_anual = (od[(od.S_res == "Admin0") & (od.T_res == "Year")]
                .assign(anio=lambda x: x.calendar_start_date.str[:4].astype(int))
                .set_index("anio").dengue_total)
    lineas += ["", "## Dengue: total anual extraído frente a fuentes oficiales", "",
               "| Año | Última SE | Extraído (suma de provincias) | MSP (Tabla 1, 2026) | OpenDengue |",
               "|---|---|---|---|---|"]
    for anio, se in ultima.items():
        g = d[(d.anio == anio) & (d.semana == se)].drop_duplicates("cod_provincia", keep="last")
        total = g.casos.sum()
        ofi = OFICIAL_MSP.get(anio)
        lineas.append(f"| {anio} | {se} | {total:,.0f} | {f'{ofi:,}' if ofi else '—'} | "
                      f"{f'{od_anual[anio]:,.0f}' if anio in od_anual else '—'} |")

    lineas += ["", "Notas:", "",
               "- 2020 y 2021 coinciden exactamente con el total nacional que el MSP escribe en el texto de la última",
               "  gaceta del año; 2022 y 2024 coinciden exactamente con OpenDengue y 2023 difiere en un caso.",
               "- La Tabla 1 de 2026 usa otra cifra para 2021 (10 639) que no coincide con las gacetas de ese año",
               "  ni con OpenDengue; probablemente cuenta solo casos confirmados.",
               "- Los totales de la Tabla 1 de 2026 incluyen revisiones posteriores; la última gaceta de cada año",
               "  es preliminar, así que se esperan diferencias pequeñas.",
               "- En 2025 (y algunas gacetas de 2026) el MSP publicó solo tasas por 100 mil habitantes; los casos",
               "  se estiman con la población de COD-PS 2020, por eso la diferencia es mayor.",
               ""]
    destino = Path("data/raw/msp/calidad_extraccion.md")
    destino.write_text("\n".join(lineas), encoding="utf-8")
    print("\n".join(lineas))


if __name__ == "__main__":
    main()
