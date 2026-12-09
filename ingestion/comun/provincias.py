"""Catálogo de provincias del Ecuador (códigos DPA del INEC) y normalización de nombres."""
import re
import unicodedata

# código INEC, nombre oficial, alias que aparecen en las gacetas (ya normalizados)
PROVINCIAS = [
    ("01", "Azuay", ["AZUAY"]),
    ("02", "Bolívar", ["BOLIVAR"]),
    ("03", "Cañar", ["CANAR"]),
    ("04", "Carchi", ["CARCHI"]),
    ("05", "Cotopaxi", ["COTOPAXI"]),
    ("06", "Chimborazo", ["CHIMBORAZO"]),
    ("07", "El Oro", ["EL ORO"]),
    ("08", "Esmeraldas", ["ESMERALDAS"]),
    ("09", "Guayas", ["GUAYAS"]),
    ("10", "Imbabura", ["IMBABURA"]),
    ("11", "Loja", ["LOJA"]),
    ("12", "Los Ríos", ["LOS RIOS"]),
    ("13", "Manabí", ["MANABI"]),
    ("14", "Morona Santiago", ["MORONA SANTIAGO", "MORONA"]),
    ("15", "Napo", ["NAPO"]),
    ("16", "Pastaza", ["PASTAZA"]),
    ("17", "Pichincha", ["PICHINCHA"]),
    ("18", "Tungurahua", ["TUNGURAHUA"]),
    ("19", "Zamora Chinchipe", ["ZAMORA CHINCHIPE", "ZAMORA"]),
    ("20", "Galápagos", ["GALAPAGOS"]),
    ("21", "Sucumbíos", ["SUCUMBIOS"]),
    ("22", "Orellana", ["ORELLANA"]),
    ("23", "Santo Domingo de los Tsáchilas", ["SANTO DOMINGO DE LOS TSACHILAS", "SANTO DOMINGO"]),
    ("24", "Santa Elena", ["SANTA ELENA"]),
]

NOMBRE = {cod: nombre for cod, nombre, _ in PROVINCIAS}

# alias ordenados del más largo al más corto para que "SANTO DOMINGO DE LOS TSACHILAS" gane a "SANTO DOMINGO"
ALIAS = sorted(((a, cod) for cod, _, aliases in PROVINCIAS for a in aliases), key=lambda x: -len(x[0]))


def normalizar(texto: str) -> str:
    """Mayúsculas, sin tildes ni caracteres raros, espacios simples."""
    t = unicodedata.normalize("NFKD", texto).encode("ascii", "ignore").decode()
    t = re.sub(r"[ \t]+", " ", t.upper())
    return t.strip()


RECORTADO = re.compile(r"^([A-Z][A-Z ]*?)\s*(?:\.\.+|…)\s*(.*)$")


def buscar_al_inicio(linea_normalizada: str):
    """Si la línea empieza con el nombre de una provincia devuelve (codigo, resto_de_la_linea).

    Acepta nombres recortados por la tabla ("MORONA SA..", "LOS TSAC..").
    """
    m = RECORTADO.match(linea_normalizada)
    if m and len(m.group(1)) >= 4:
        prefijo, resto = m.group(1).strip(), m.group(2)
        codigos = {cod for alias, cod in ALIAS if prefijo in alias}
        if len(codigos) == 1:
            return codigos.pop(), resto
    for alias, cod in ALIAS:
        if linea_normalizada.startswith(alias) and (
            len(linea_normalizada) == len(alias) or not linea_normalizada[len(alias)].isalpha()
        ):
            return cod, linea_normalizada[len(alias):].strip()
    return None
