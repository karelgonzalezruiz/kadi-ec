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

from ingestion.comun.provincias import NOMBRE, buscar_al_inicio, normalizar

ENTERO = re.compile(r"^\d{1,3}(?:\.\d{3})*$")
DECIMAL = re.compile(r"^\d{1,3}(?:\.\d{3})*,\d+$")
TITULO_TABLA = re.compile(r"PROVINCIA")
NOMBRE_NORMAL = {cod: normalizar(nombre) for cod, nombre in NOMBRE.items()}
VERIFICADA = "= "  # marca de las filas cuya suma coincide con el total impreso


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
    semana_dato: int | None  # la del encabezado de la tabla
    fecha_corte: str | None
    semana_portada: int | None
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


def leer_fila_verificada(linea: str) -> Fila | None:
    """Fila de una tabla ya comprobada contra su total (ver filas_verificadas)."""
    if not linea.startswith(VERIFICADA):
        return None
    cod, resto = buscar_al_inicio(linea[len(VERIFICADA):])
    return Fila(cod, a_entero(resto), [a_entero(resto)])


def a_decimal(token: str) -> float:
    return float(token.replace(".", "").replace(",", "."))


def decimales(token: str) -> int:
    return len(token.partition(",")[2])


def leer_fila_tasas(linea: str) -> Fila | None:
    """Fila con tasas por 100 mil habitantes (gacetas de 2025): el total es la suma de las tasas por tipo.

    El total puede diferir de la suma por el redondeo de cada tasa, y en varias gacetas sale
    cortado por el borde de la página ("1.979" por 1.979,34); ahí vale la suma de las partes.
    """
    encontrado = buscar_al_inicio(linea)
    if not encontrado:
        return None
    cod, resto = encontrado
    tokens = resto.split()
    valores = []
    acumulado = 0.0
    for k, tok in enumerate(tokens):
        if not DECIMAL.match(tok):
            break  # columnas de casos, otra tabla o un total cortado
        v = a_decimal(tok)
        # cada tasa y el total vienen redondeados: el margen crece con el número de partes
        margen = 0.02 if k < 2 else max(0.02 * k, 0.5 * (k + 1) / 10 ** decimales(tok) + 1e-6)
        if k >= 1 and v > 0 and abs(v - acumulado) <= margen:
            return Fila(cod, v, valores, "tasa_100k")
        acumulado += v
        valores.append(v)
    # total cortado por el borde: es el último texto de la fila y coincide con el inicio de la suma
    cortado = tokens[-1].rstrip(",") if tokens else ""
    partes = [a_decimal(t) for t in tokens[:-1] if DECIMAL.match(t)]
    if partes and len(partes) == len(tokens) - 1 and (ENTERO.match(cortado) or DECIMAL.match(cortado)):
        suma, total = sum(partes), a_decimal(cortado)
        margen = 0.5 * len(partes) / 10 ** decimales(tokens[0]) + 1e-6
        if decimales(cortado) < decimales(tokens[0]) and total - margen <= suma < total + 1 / 10 ** decimales(cortado) + margen:
            return Fila(cod, round(suma, 2), partes, "tasa_100k")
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
            semana_portada=buscar_semana_portada(primera),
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
            res.semana_dato = buscar_semana_tabla(texto_paginas[mejor[0]])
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

    def paginas_candidatas(self, texto_paginas):
        # DCSA, DG y DSSA son las clases de dengue: hay tablas sin título, solo con ellas
        propias = [i for i, t in enumerate(texto_paginas) if "DSSA" in t[:400] and "TASA" in t[:400]]
        return propias or super().paginas_candidatas(texto_paginas)


class LeptospirosisTablaVerificada(Estrategia):
    """Gacetas de 2020 y 2021 con una sola columna de casos: en la fila no hay una suma que
    comprobar, así que la tabla solo vale si sus provincias suman el total impreso."""
    nombre = "leptospirosis_tabla_verificada"
    enfermedad = "leptospirosis"
    lector = staticmethod(leer_fila_verificada)

    def aplica(self, texto_paginas):
        return any("LEPTOSPIROSIS" in t and VERIFICADA in t for t in texto_paginas)

    def paginas_candidatas(self, texto_paginas):
        return [i for i, t in enumerate(texto_paginas) if "LEPTOSPIROSIS" in t]


class LeptospirosisTablaCasos(Estrategia):
    """Gacetas zoonóticas: tabla 'casos de leptospirosis por provincia'."""
    nombre = "leptospirosis_tabla_casos"
    enfermedad = "leptospirosis"

    def aplica(self, texto_paginas):
        return any("LEPTOSPIROSIS" in t for t in texto_paginas)

    def paginas_candidatas(self, texto_paginas):
        return [i for i, t in enumerate(texto_paginas) if "LEPTOSPIROSIS" in t] or list(range(len(texto_paginas)))


def suma(r: Resultado) -> float:
    return sum(f.total for f in r.filas.values())


ESTRATEGIAS = {
    "dengue": [DengueTablaCasos(), DengueTablaTasas()],
    "leptospirosis": [LeptospirosisTablaCasos(), LeptospirosisTablaVerificada()],
}
TABLA_COMPLETA = 22


def extraer(enfermedad: str, texto_paginas: list[str], anio: int | None = None) -> Resultado | None:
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
    verificada = next((r for r in resultados if r.filas and r.estrategia == LeptospirosisTablaVerificada.nombre), None)
    otras = [r for r in resultados if r.estrategia != LeptospirosisTablaVerificada.nombre]
    mejor = max(otras, key=lambda r: len(r.filas), default=None)
    # La comprobada gana si no baja el total: en las gacetas con varias columnas puede cuadrar
    # la de la semana y no la del acumulado. Las de una sola columna son de 2020 a 2022.
    if verificada and (suma(verificada) >= suma(mejor) if mejor and mejor.filas else anio is not None and anio <= 2022):
        return verificada
    return mejor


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


def buscar_semana_portada(texto: str) -> int | None:
    """Semana que declara la portada. El MSP a veces publica la tabla con
    el encabezado de la semana anterior, pero actualiza la portada."""
    # solo la frase de la portada: el texto también menciona rangos y semanas de otros años
    for patron in (r"CORRESPONDIENTE\s+A\s+LA\s+SEMANA\s+EPIDEMIOLOGICA\s*\(SE\)\s*(\d{1,2})", r"HASTA\s*LA\s*SEMANA\s*EPIDEMIOLOGICA\s*(\d{1,2})"):
        m = re.search(patron, texto)
        if m and 1 <= int(m.group(1)) <= 53:
            return int(m.group(1))
    return None


def buscar_semana_tabla(texto: str) -> int | None:
    """Última semana de la tabla: 'SE 01-51 SE 52', 'SE 01-46 SE_47', 'SE 01-42 43 TOTAL'..."""
    m = re.search(r"SE\s*0?1\s*-\s*(\d{1,2})\s+SE[\s_-]*(\d{1,2})", texto) or re.search(
        r"SE\s*0?1\s*-\s*(\d{1,2})\s+(\d{1,2})\s+TOTAL", texto)
    if m:
        previa, ultima = int(m.group(1)), int(m.group(2))
        # si el PDF parte el número en dos ('SE 01-22 SE 2 3'), vale la que sigue a la anterior
        return ultima if ultima > previa else previa + 1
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


def filas_verificadas(palabras: list[dict]) -> list[str]:
    """Filas 'PROVINCIA casos' de las tablas cuya suma coincide con su fila TOTAL.

    Se ubican por coordenadas (nombres en la columna de TOTAL, números en la columna de cada
    total) para no confundirlas con las etiquetas del mapa. Vale la última columna que cuadra.
    """
    for tot in (w for w in palabras if w["text"] == "TOTAL"):
        fila_total = [w for w in palabras if ENTERO.match(w["text"]) and abs(w["top"] - tot["top"]) < 4
                      and tot["x1"] < w["x0"] < tot["x1"] + 260]
        nombres = []
        for w in palabras:
            if w["top"] >= tot["top"] or not -45 < w["x0"] - tot["x0"] < 12:  # TOTAL a veces va centrado
                continue
            linea = " ".join(o["text"] for o in sorted(
                (o for o in palabras if abs(o["top"] - w["top"]) < 3 and w["x0"] <= o["x0"] < w["x0"] + 170),
                key=lambda o: o["x0"]))
            encontrado = buscar_al_inicio(linea)
            if encontrado:
                nombres.append((w["top"], encontrado[0]))
        # solo la tabla de este total: las filas seguidas hacia arriba
        propias: dict[str, float] = {}
        limite = tot["top"]
        for top, cod in sorted(nombres, reverse=True):
            if limite - top > 45 or cod in propias:
                break
            propias[cod], limite = top, top
        for celda in sorted(fila_total, key=lambda w: -w["x0"]):
            centro = (celda["x0"] + celda["x1"]) / 2
            columna = [w for w in palabras if ENTERO.match(w["text"]) and abs((w["x0"] + w["x1"]) / 2 - centro) < 9]
            valores = {}
            for cod, top in propias.items():
                cerca = min((w for w in columna if abs(w["top"] - top) < 9), key=lambda w: abs(w["top"] - top), default=None)
                if cerca:
                    valores[cod] = a_entero(cerca["text"])
            if len(valores) >= 2 and sum(valores.values()) == a_entero(celda["text"]):
                return [f"{VERIFICADA}{NOMBRE_NORMAL[cod]} {v}" for cod, v in valores.items()]
    return []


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
    if "LEPTOSPIROSIS" in texto:
        extra.extend(filas_verificadas(palabras))
    if extra:
        texto = "\n".join(extra) + "\n" + texto
    return texto


def leer_pdf(ruta: str) -> list[str]:
    with pdfplumber.open(ruta) as pdf:
        return [texto_de_pagina(p) for p in pdf.pages]
