"""Extracción de casos por provincia desde las gacetas del MSP.

Cada gaceta trae una tabla de casos por provincia con el acumulado del año. El
formato cambió varias veces (2020 a 2026), así que se usa el patrón Strategy:
cada estrategia sabe reconocer su formato a partir del texto del PDF y una
fábrica elige la primera que aplica.

Todas las estrategias comparten la misma validación: en una fila válida algún
número es igual a la suma de los anteriores (acumulado + semana = total, o
DSSA + DCSA + DG = total). Así se descartan las etiquetas de los mapas, que
pdfplumber mezcla con el texto de la tabla.
"""
from __future__ import annotations

import re
from abc import ABC, abstractmethod
from dataclasses import dataclass, field

import pdfplumber

from ingestion.comun.provincias import buscar_al_inicio, normalizar

ENTERO = re.compile(r"^\d{1,3}(?:\.\d{3})*$")
DECIMAL = re.compile(r"^\d{1,3}(?:\.\d{3})*,\d+$")
TITULO_TABLA = re.compile(r"PROVINCIA")


@dataclass
class Fila:
    cod_provincia: str
    total: float
    numeros: list[float]
    tipo: str = "casos"  # "casos" o "tasa_100k"


@dataclass
class Resultado:
    enfermedad: str
    anio: int | None
    semana_gaceta: int | None
    semana_dato: int | None
    fecha_corte: str | None
    estrategia: str
    pagina: int | None
    filas: dict[str, Fila] = field(default_factory=dict)
    total_nacional_texto: int | None = None
    observaciones: list[str] = field(default_factory=list)


def a_entero(token: str) -> int:
    return int(token.replace(".", ""))


def total_por_suma(enteros: list[int]) -> tuple[int, list[int]] | None:
    """Busca el primer k tal que enteros[k] == suma(enteros[:k]); ese es el total."""
    acumulado = 0
    for k, valor in enumerate(enteros):
        if k >= 1 and valor == acumulado and valor > 0:
            return valor, enteros[:k]
        acumulado += valor
    return None


def leer_fila(linea: str) -> Fila | None:
    encontrado = buscar_al_inicio(linea)
    if not encontrado:
        return None
    cod, resto = encontrado
    tokens = resto.split()
    # nombres partidos en dos líneas o con sufijos ("DE LOS TSACHILAS")
    while tokens and tokens[0] in {"DE", "LOS", "TSACHILAS", "CHINCHIPE", "SANTIAGO"}:
        tokens.pop(0)
    enteros = []
    for tok in tokens:
        if ENTERO.match(tok):
            enteros.append(a_entero(tok))
        elif DECIMAL.match(tok):
            continue  # tasas por 100 mil habitantes
        else:
            break  # empieza el ruido del mapa
    if not enteros:
        return None
    if len(enteros) == 1:
        return None
    res = total_por_suma(enteros)
    if not res:
        return None
    total, partes = res
    return Fila(cod, total, partes)


def a_decimal(token: str) -> float:
    return float(token.replace(".", "").replace(",", "."))


def leer_fila_tasas(linea: str) -> Fila | None:
    """Fila con tasas por 100 mil habitantes (gacetas de 2025): el total es la suma de las tasas por tipo."""
    encontrado = buscar_al_inicio(linea)
    if not encontrado:
        return None
    cod, resto = encontrado
    valores = []
    for tok in resto.split():
        if DECIMAL.match(tok):
            valores.append(a_decimal(tok))
        elif ENTERO.match(tok):
            break  # columnas de casos u otra tabla
        else:
            break
    acumulado = 0.0
    for k, v in enumerate(valores):
        if k >= 1 and v > 0 and abs(v - acumulado) <= 0.02 * max(1, k):
            return Fila(cod, v, valores[:k], "tasa_100k")
        acumulado += v
    return None


class Estrategia(ABC):
    nombre = "base"
    enfermedad = ""
    lector = staticmethod(leer_fila)

    @abstractmethod
    def aplica(self, texto_paginas: list[str]) -> bool: ...

    def paginas_candidatas(self, texto_paginas: list[str]) -> list[int]:
        return list(range(len(texto_paginas)))

    def extraer(self, texto_paginas: list[str]) -> Resultado:
        primera = texto_paginas[0]
        res = Resultado(
            enfermedad=self.enfermedad,
            anio=buscar_anio(texto_paginas),
            semana_gaceta=buscar_semana_gaceta(primera),
            semana_dato=None,
            fecha_corte=buscar_corte(primera),
            estrategia=self.nombre,
            pagina=None,
        )
        mejor: tuple[int, dict[str, Fila], int] | None = None
        for i in self.paginas_candidatas(texto_paginas):
            filas: dict[str, Fila] = {}
            for linea in texto_paginas[i].splitlines():
                fila = self.lector(linea)
                if fila and fila.cod_provincia not in filas:
                    filas[fila.cod_provincia] = fila
            if filas and (mejor is None or len(filas) > len(mejor[1])):
                mejor = (i, filas, len(filas))
        if mejor:
            res.pagina = mejor[0] + 1
            res.filas = mejor[1]
            res.semana_dato = buscar_semana_tabla(texto_paginas[mejor[0]]) or res.semana_gaceta
        else:
            res.observaciones.append("sin tabla por provincia")
        res.total_nacional_texto = buscar_total_nacional(primera + "\n" + "\n".join(texto_paginas[1:3]), self.enfermedad)
        return res


class DengueTablaCasos(Estrategia):
    """Gacetas vectoriales: tabla 'casos (confirmados) de dengue por provincia'."""
    nombre = "dengue_tabla_casos"
    enfermedad = "dengue"

    def aplica(self, texto_paginas):
        todo = "\n".join(texto_paginas)
        return "DENGUE" in todo and ("VECTOR" in todo or "ETV" in todo)

    def paginas_candidatas(self, texto_paginas):
        candidatas = []
        for i, t in enumerate(texto_paginas):
            titulos = [l for l in t.splitlines() if "PROVINCIA" in l]
            tiene_dengue = any("DENGUE" in l for l in titulos) or "DENGUE" in t[:400]
            otra = any(k in t[:400] for k in ("LEISHMANIASIS", "LESHMANIASIS", "MALARIA", "CHAGAS", "PALUDISMO"))
            if tiene_dengue and not otra:
                candidatas.append(i)
        return candidatas or list(range(len(texto_paginas)))


class DengueTablaTasas(DengueTablaCasos):
    """Gacetas de 2025: la tabla por provincia solo trae tasas por 100 mil habitantes."""
    nombre = "dengue_tabla_tasas"
    lector = staticmethod(leer_fila_tasas)


class LeptospirosisTablaCasos(Estrategia):
    """Gacetas zoonóticas: tabla 'casos de leptospirosis por provincia'."""
    nombre = "leptospirosis_tabla_casos"
    enfermedad = "leptospirosis"

    def aplica(self, texto_paginas):
        return any("LEPTOSPIROSIS" in t for t in texto_paginas)

    def paginas_candidatas(self, texto_paginas):
        return [i for i, t in enumerate(texto_paginas) if "LEPTOSPIROSIS" in t] or list(range(len(texto_paginas)))


ESTRATEGIAS = {
    "dengue": [DengueTablaCasos(), DengueTablaTasas()],
    "leptospirosis": [LeptospirosisTablaCasos()],
}
TABLA_COMPLETA = 22


def extraer(enfermedad: str, texto_paginas: list[str]) -> Resultado | None:
    """Fábrica: aplica las estrategias que reconocen el documento y se queda con la
    que lee más provincias. Una tabla de casos casi completa gana de inmediato."""
    resultados = []
    for e in ESTRATEGIAS[enfermedad]:
        if not e.aplica(texto_paginas):
            continue
        r = e.extraer(texto_paginas)
        if e.lector is leer_fila and len(r.filas) >= TABLA_COMPLETA:
            return r
        resultados.append(r)
    return max(resultados, key=lambda r: len(r.filas), default=None)


# ---------- Metadatos de la gaceta ----------

def buscar_anio(texto_paginas: list[str]) -> int | None:
    t = "\n".join(texto_paginas[:2])
    for patron in (r"ANO\s+(20[12]\d)", r"ECUADOR[, ]+(20[12]\d)", r"\b(20[12]\d)\b"):
        m = re.search(patron, t)
        if m:
            return int(m.group(1))
    return None


def buscar_semana_gaceta(texto: str) -> int | None:
    for patron in (r"SEMANA EPIDEMIOLOGICA\s*\(SE\)\s*(\d{1,2})", r"\bSE\s*(?:0?1\s*(?:-|A|AL)\s*)?(\d{1,2})\b"):
        m = re.search(patron, texto)
        if m:
            return int(m.group(1))
    return None


def buscar_semana_tabla(texto: str) -> int | None:
    """Última semana de la tabla: 'SE 01-51 SE 52' o 'SE 1 - 46 ... SE - 47'."""
    m = re.search(r"SE\s*0?1\s*-\s*(\d{1,2})\s+SE\s*-?\s*(\d{1,2})", texto)
    if m:
        return int(m.group(2))
    m = re.search(r"SE\s*0?1\s*-\s*(\d{1,2})", texto)
    if m:
        return int(m.group(1))
    return None


def buscar_corte(texto: str) -> str | None:
    m = re.search(r"CORTE[^0-9]{0,20}(\d{1,2})[/-](\d{1,2})[/-](\d{2,4})", texto)
    if not m:
        return None
    d, mth, y = m.groups()
    y = ("20" + y) if len(y) == 2 else y
    return f"{y}-{int(mth):02d}-{int(d):02d}"


def buscar_total_nacional(texto: str, enfermedad: str) -> int | None:
    patron = rf"(?:TOTAL DE|SE HAN NOTIFICADO(?: HASTA EL MOMENTO)?(?: UN TOTAL DE)?)\s*([\d\.\s]+?)\s*CASOS(?: DE {enfermedad.upper()})?"
    for m in re.finditer(patron, texto):
        numero = re.sub(r"[^\d]", "", m.group(1))
        if numero:
            return int(numero)
    return None


def lineas_por_caracteres(chars: list[dict], x_min: float, x_max: float, y_min: float) -> list[str]:
    """Reconstruye filas de tabla a partir de caracteres sueltos.

    Algunas gacetas usan negrita simulada (cada letra se dibuja dos veces) y
    filas donde el nombre y los números quedan a alturas un poco distintas;
    extract_words las parte mal. Aquí se descartan duplicados, se unen los
    caracteres que se tocan y se agrupan las filas con tolerancia vertical.
    """
    cs = [c for c in chars if c["top"] >= y_min and c["x0"] >= x_min and c["x1"] <= x_max]
    cs.sort(key=lambda c: (c["top"], c["x0"]))
    filas: list[list[dict]] = []
    for c in cs:
        if filas and c["top"] - filas[-1][0]["top"] <= 4.5:
            filas[-1].append(c)
        else:
            filas.append([c])
    lineas = []
    for fila in filas:
        fila.sort(key=lambda c: c["x0"])
        texto, prev = "", None
        for c in fila:
            if c["text"].isspace():
                texto += " "
                prev = c
                continue
            if prev is not None:
                if c["text"] == prev["text"] and abs(c["x0"] - prev["x0"]) < 1.0:
                    continue  # duplicado de negrita simulada
                hueco = c["x0"] - prev["x1"]
                if hueco > max(1.6, 0.22 * c["size"]):
                    texto += " "
            texto += c["text"]
            prev = c
        lineas.append(normalizar(texto))
    return lineas


def texto_de_pagina(pagina) -> str:
    """Texto normal de la página más, si hay tabla por provincia, sus filas sin el ruido del mapa."""
    texto = normalizar(pagina.extract_text() or "")
    palabras = [dict(w, text=normalizar(w["text"])) for w in pagina.extract_words()]
    extra = []
    # cada columna "TOTAL" marca el borde derecho de una tabla; el izquierdo es el
    # encabezado "PROVINCIA" de la misma franja o, si no existe, el margen de la página
    for tot in (w for w in palabras if w["text"] == "TOTAL"):
        cabs = [w for w in palabras if w["text"] == "PROVINCIA" and abs(w["top"] - tot["top"]) < 15 and w["x0"] < tot["x0"]]
        cab = min(cabs, key=lambda c: (abs(c["top"] - tot["top"]), tot["x0"] - c["x0"])) if cabs else None
        x_min = cab["x0"] - 6 if cab else 0
        y_min = min(tot["top"], cab["top"] if cab else tot["top"]) - 2
        extra.extend(lineas_por_caracteres(pagina.chars, x_min, tot["x1"] + 6, y_min))
    if extra:
        texto = "\n".join(extra) + "\n" + texto
    return texto


def leer_pdf(ruta: str) -> list[str]:
    with pdfplumber.open(ruta) as pdf:
        return [texto_de_pagina(p) for p in pdf.pages]
