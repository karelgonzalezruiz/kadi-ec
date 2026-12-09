"""Comprueba que Earth Engine está autenticado y que el proyecto tiene acceso a Sentinel-1."""
import os

import ee

PROYECTO = os.environ.get("GEE_PROJECT", "kadi-sentinel")

ee.Initialize(project=PROYECTO)

ecuador = ee.Geometry.Rectangle([-81.1, -5.0, -75.2, 1.5])
coleccion = (
    ee.ImageCollection("COPERNICUS/S1_GRD")
    .filterBounds(ecuador)
    .filterDate("2024-01-01", "2024-02-01")
    .filter(ee.Filter.listContains("transmitterReceiverPolarisation", "VH"))
    .filter(ee.Filter.eq("instrumentMode", "IW"))
)

print(f"Proyecto: {PROYECTO}")
print(f"Imágenes Sentinel-1 (VH) sobre Ecuador en enero de 2024: {coleccion.size().getInfo()}")
