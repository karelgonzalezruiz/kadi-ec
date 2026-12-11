"""Foto de perfil del bot de Telegram: el isotipo de KADI en blanco sobre fondo negro.

Lee docs/brand/kadi-isotipo-blanco.svg (trazos M, H, V, L, C y Z) y lo dibuja centrado en un
cuadrado de 640 x 640 px. Telegram recorta la foto en un círculo, así que la K ocupa el centro
con margen. Uso: .venv/Scripts/python informe/avatar_bot.py
"""
from __future__ import annotations

import re
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt  # noqa: E402
from matplotlib.patches import PathPatch  # noqa: E402
from matplotlib.path import Path as Trazo  # noqa: E402

RAIZ = Path(__file__).resolve().parent.parent
SVG = RAIZ / "docs" / "brand" / "kadi-isotipo-blanco.svg"
SALIDA = RAIZ / "docs" / "brand" / "kadi-bot-avatar.png"
LADO_PX = 640
OCUPA = 0.58  # fracción del lado que ocupa el ancho del isotipo (cabe dentro del círculo)


def trazo(d: str) -> Trazo:
    """Convierte un atributo d de SVG con comandos absolutos M, H, V, L, C y Z."""
    vertices, codigos = [], []
    x = y = 0.0
    inicio = (0.0, 0.0)
    for cmd, args in re.findall(r"([MHVLCZ])([^MHVLCZ]*)", d):
        n = [float(v) for v in re.findall(r"-?\d+(?:\.\d+)?", args)]
        if cmd == "M":
            x, y = n[0], n[1]
            inicio = (x, y)
            vertices.append((x, y))
            codigos.append(Trazo.MOVETO)
        elif cmd == "H":
            x = n[0]
            vertices.append((x, y))
            codigos.append(Trazo.LINETO)
        elif cmd == "V":
            y = n[0]
            vertices.append((x, y))
            codigos.append(Trazo.LINETO)
        elif cmd == "L":
            for i in range(0, len(n), 2):
                x, y = n[i], n[i + 1]
                vertices.append((x, y))
                codigos.append(Trazo.LINETO)
        elif cmd == "C":
            for i in range(0, len(n), 6):
                vertices += [(n[i], n[i + 1]), (n[i + 2], n[i + 3]), (n[i + 4], n[i + 5])]
                codigos += [Trazo.CURVE4] * 3
                x, y = n[i + 4], n[i + 5]
        elif cmd == "Z":
            vertices.append(inicio)
            codigos.append(Trazo.CLOSEPOLY)
    # en SVG el eje y crece hacia abajo
    return Trazo([(vx, -vy) for vx, vy in vertices], codigos)


def main() -> None:
    texto = SVG.read_text(encoding="utf-8")
    trazos = [trazo(d) for d in re.findall(r'd="([^"]+)"', texto)]
    xs = [v[0] for t in trazos for v in t.vertices]
    ys = [v[1] for t in trazos for v in t.vertices]
    ancho, alto = max(xs) - min(xs), max(ys) - min(ys)
    cx, cy = (max(xs) + min(xs)) / 2, (max(ys) + min(ys)) / 2
    medio = ancho / OCUPA / 2

    figura = plt.figure(figsize=(LADO_PX / 100, LADO_PX / 100), dpi=100)
    eje = figura.add_axes((0, 0, 1, 1))
    eje.set_facecolor("#0B0B0B")
    figura.patch.set_facecolor("#0B0B0B")
    for t in trazos:
        eje.add_patch(PathPatch(t, facecolor="#FFFFFF", edgecolor="none"))
    eje.set_xlim(cx - medio, cx + medio)
    eje.set_ylim(cy - medio, cy + medio)
    eje.set_aspect("equal")
    eje.axis("off")
    figura.savefig(SALIDA, dpi=100, facecolor="#0B0B0B")
    print(f"[avatar] {SALIDA.relative_to(RAIZ)} ({LADO_PX} x {LADO_PX} px, isotipo de {ancho:.0f} x {alto:.0f})")


if __name__ == "__main__":
    main()
