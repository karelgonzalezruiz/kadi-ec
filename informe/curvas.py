"""Curvas ROC y precisión-recall del modelo ganador para el informe (APA 7).

Lee de PostgreSQL/PostGIS (capa de servicio) las probabilidades del modelo ganador con su
etiqueta real, separadas en validación walk-forward (2022-2024) y prueba fuera de muestra
(2025-2026), y dibuja una figura por enfermedad con los tres horizontes. En cada panel se
marca el punto de operación (el umbral elegido) y la línea base de persistencia. Los AUC
que se rotulan son los de la tabla metrica (Spark MLlib), los mismos de la API y el boletín.

Uso, desde la raíz del repositorio y con el clúster levantado:
    .venv/Scripts/python -m pip install -r informe/requirements.txt
    .venv/Scripts/python informe/curvas.py
Deja las figuras en docs/informe/figuras/.
"""
from __future__ import annotations

import csv
import io
import subprocess
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt  # noqa: E402
import numpy as np  # noqa: E402
from matplotlib.lines import Line2D  # noqa: E402
from matplotlib.ticker import FuncFormatter  # noqa: E402

RAIZ = Path(__file__).resolve().parent.parent
SALIDA = RAIZ / "docs" / "informe" / "figuras"
NEGRO = "#0B0B0B"
GRIS = "#9CA3AF"
ROJO = "#C62828"
HORIZONTES = (2, 3, 4)
SALTO = chr(10)
ENFERMEDADES = {"dengue": "Dengue", "leptospirosis": "Leptospirosis"}
COMA = FuncFormatter(lambda x, _: f"{x:.1f}".replace(".", ","))


def consultar(sql: str) -> list[dict[str, str]]:
    """Ejecuta la consulta con psql dentro del contenedor de PostgreSQL y devuelve las filas."""
    salida = subprocess.run(
        ["docker", "compose", "exec", "-T", "postgres", "psql", "-U", "kadi", "-d", "kadi",
         "-c", f"\\copy ({sql}) to stdout with csv header"],
        cwd=RAIZ, check=True, capture_output=True, text=True, encoding="utf-8",
    ).stdout
    return list(csv.DictReader(io.StringIO(salida)))


def curvas(y: np.ndarray, p: np.ndarray) -> tuple[np.ndarray, np.ndarray, np.ndarray, np.ndarray, float, float]:
    """Devuelve fpr, tpr, recall y precisión (por umbral descendente), AUC ROC y AUC PR."""
    orden = np.argsort(-p, kind="mergesort")
    y = y[orden]
    vp = np.cumsum(y)
    fp = np.cumsum(1 - y)
    positivos = max(vp[-1], 1)
    negativos = max(fp[-1], 1)
    tpr = np.concatenate([[0], vp / positivos])
    fpr = np.concatenate([[0], fp / negativos])
    recall = vp / positivos
    precision = vp / (vp + fp)
    auc_roc = float(np.trapezoid(tpr, fpr))
    # solo para comparar en consola: la figura muestra los AUC oficiales de Spark (tabla metrica)
    auc_pr = float(np.sum(np.diff(np.concatenate([[0], recall])) * precision))
    return fpr, tpr, np.concatenate([[0], recall]), np.concatenate([[1], precision]), auc_roc, auc_pr


def punto(y: np.ndarray, p: np.ndarray, umbral: float) -> tuple[float, float, float]:
    """Recall, precisión y tasa de falsos positivos con el umbral dado."""
    alerta = p >= umbral
    vp = float(np.sum(alerta & (y == 1)))
    fp = float(np.sum(alerta & (y == 0)))
    recall = vp / max(np.sum(y == 1), 1)
    precision = vp / max(vp + fp, 1)
    fpr = fp / max(np.sum(y == 0), 1)
    return recall, precision, fpr


def main() -> None:
    SALIDA.mkdir(parents=True, exist_ok=True)
    plt.rcParams.update({"font.family": "DejaVu Sans", "font.size": 9, "axes.edgecolor": GRIS,
                         "axes.spines.top": False, "axes.spines.right": False})
    filas = consultar("SELECT enfermedad, horizonte, anio, probabilidad, brote_real FROM prediccion "
                      "WHERE brote_real IS NOT NULL AND anio >= 2022")
    metricas = consultar("SELECT enfermedad, horizonte, modelo, conjunto, ganador, umbral, recall, \"precision\", "
                         "auc_roc, auc_pr FROM metrica")
    umbral = {(m["enfermedad"], int(m["horizonte"])): float(m["umbral"]) for m in metricas
              if m["ganador"] in ("t", "true") and m["conjunto"] == "prueba"}
    ganador = {(m["enfermedad"], int(m["horizonte"])): m["modelo"] for m in metricas
               if m["ganador"] in ("t", "true") and m["conjunto"] == "prueba"}
    # AUC oficiales (Spark MLlib, los mismos de la API, el boletín y el informe) del modelo ganador
    oficial = {(m["enfermedad"], int(m["horizonte"]), m["conjunto"]): (float(m["auc_roc"]), float(m["auc_pr"]))
               for m in metricas if m["modelo"] == ganador.get((m["enfermedad"], int(m["horizonte"])))}
    persistencia = {(m["enfermedad"], int(m["horizonte"])): (float(m["recall"]), float(m["precision"]))
                    for m in metricas if m["modelo"] == "persistencia" and m["conjunto"] == "prueba"}

    resumen = []
    for enf, nombre in ENFERMEDADES.items():
        figura, ejes = plt.subplots(2, 3, figsize=(10, 6.8), layout="constrained")
        for j, h in enumerate(HORIZONTES):
            datos = [f for f in filas if f["enfermedad"] == enf and int(f["horizonte"]) == h]
            roc, pr = ejes[0][j], ejes[1][j]
            aucs_roc, aucs_pr = [], []
            for conjunto, clave, desde, hasta, estilo, color in (("validación 2022-2024", "validacion", 2022, 2024, "--", GRIS),
                                                                  ("prueba 2025-2026", "prueba", 2025, 9999, "-", NEGRO)):
                parte = [f for f in datos if desde <= int(f["anio"]) <= hasta]
                if not parte:
                    continue
                y = np.array([1 if float(f["brote_real"]) >= 0.5 else 0 for f in parte])
                p = np.array([float(f["probabilidad"]) for f in parte])
                fpr, tpr, rec, prec, a_roc, a_pr = curvas(y, p)
                roc.plot(fpr, tpr, estilo, color=color, lw=1.4)
                pr.plot(rec, prec, estilo, color=color, lw=1.4)
                nombre_corto = conjunto.split(" ")[0]
                o_roc, o_pr = oficial.get((enf, h, clave), (a_roc, a_pr))
                aucs_roc.append(f"AUC {nombre_corto} {o_roc:.3f}".replace(".", ","))
                aucs_pr.append(f"AUC {nombre_corto} {o_pr:.3f}".replace(".", ","))
                if desde == 2025:
                    u = umbral.get((enf, h))
                    if u is not None:
                        r_u, p_u, f_u = punto(y, p, u)
                        roc.plot(f_u, r_u, "o", color=ROJO, ms=6)
                        pr.plot(r_u, p_u, "o", color=ROJO, ms=6)
                        aucs_pr.append(f"umbral {u:.2f}".replace(".", ","))
                    prevalencia = float(np.mean(y))
                    pr.axhline(prevalencia, color=GRIS, lw=0.8, ls=":")
                    resumen.append((nombre, h, ganador.get((enf, h), "?"), o_roc, o_pr, a_pr, prevalencia))
            if (enf, h) in persistencia:
                r_b, p_b = persistencia[(enf, h)]
                pr.plot(r_b, p_b, "s", mfc="white", mec=NEGRO, ms=6)
            roc.plot([0, 1], [0, 1], ":", color=GRIS, lw=0.8)
            roc.set(title=f"Horizonte {h} semanas", xlabel="Tasa de falsos positivos", ylabel="Sensibilidad (recall)",
                    xlim=(0, 1), ylim=(0, 1.02))
            pr.set(xlabel="Sensibilidad (recall)", ylabel="Precisión", xlim=(0, 1), ylim=(0, 1.02))
            # coma decimal, como en el resto del informe
            for eje in (roc, pr):
                eje.xaxis.set_major_formatter(COMA)
                eje.yaxis.set_major_formatter(COMA)
            # los AUC van en la esquina que las curvas dejan libre
            roc.text(0.97, 0.04, SALTO.join(aucs_roc), transform=roc.transAxes, ha="right", va="bottom", fontsize=7.5)
            pr.text(0.97, 0.97, SALTO.join(aucs_pr), transform=pr.transAxes, ha="right", va="top", fontsize=7.5)
        leyenda = [
            Line2D([], [], color=GRIS, ls="--", lw=1.4, label="validación walk-forward 2022-2024"),
            Line2D([], [], color=NEGRO, lw=1.4, label="prueba fuera de muestra 2025-2026"),
            Line2D([], [], color=ROJO, marker="o", ls="", ms=6, label="umbral de alerta (prueba)"),
            Line2D([], [], color=NEGRO, marker="s", mfc="white", ls="", ms=6, label="persistencia (línea base)"),
            Line2D([], [], color=GRIS, ls=":", lw=0.8, label="azar (proporción de brotes)"),
        ]
        figura.legend(handles=leyenda, loc="outside lower center", ncol=3, fontsize=8, frameon=False)
        figura.suptitle(f"{nombre}: curvas ROC (arriba) y precisión-recall (abajo) del modelo ganador",
                        fontsize=11, color=NEGRO)
        destino = SALIDA / f"curvas-{enf}.png"
        figura.savefig(destino, dpi=200)
        plt.close(figura)
        print(f"[curvas] {destino.relative_to(RAIZ)}")

    print("[curvas] prueba 2025-2026 (AUC de Spark; entre paréntesis, precisión promedio por escalones):")
    for nombre, h, modelo, a_roc, a_pr, escalones, prev in resumen:
        print(f"  {nombre:<13} h{h}  {modelo:<20} AUC ROC {a_roc:.3f}  AUC PR {a_pr:.3f} ({escalones:.3f})  prevalencia {prev:.3f}")


if __name__ == "__main__":
    main()
