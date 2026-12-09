// Mapa de agua estancada para la captura del informe.
// Pegar en https://code.earthengine.google.com (proyecto kadi-sentinel) y pulsar Run.
// Muestra el agua detectada con Sentinel-1 (VH < -20 dB) durante el pico de lluvias
// de El Niño 2023-24, sin agua permanente ni pendientes fuertes.

var inicio = '2024-03-01';
var fin = '2024-03-13';

var ecuador = ee.FeatureCollection('FAO/GAUL/2015/level0')
  .filter(ee.Filter.eq('ADM0_NAME', 'Ecuador'));
var provincias = ee.FeatureCollection('FAO/GAUL/2015/level1')
  .filter(ee.Filter.eq('ADM0_NAME', 'Ecuador'));

var vh = ee.ImageCollection('COPERNICUS/S1_GRD')
  .filterBounds(ecuador)
  .filterDate(inicio, fin)
  .filter(ee.Filter.eq('instrumentMode', 'IW'))
  .filter(ee.Filter.listContains('transmitterReceiverPolarisation', 'VH'))
  .select('VH')
  .min()
  .focal_mean(50, 'circle', 'meters');

var permanente = ee.Image('JRC/GSW1_4/GlobalSurfaceWater').select('occurrence').unmask(0).gt(80);
var pendiente = ee.Terrain.slope(ee.Image('USGS/SRTMGL1_003')).gt(5);
var agua = vh.lt(-20).and(permanente.or(pendiente).not()).selfMask();

Map.centerObject(ecuador, 7);
Map.addLayer(vh.clip(ecuador), {min: -25, max: 0}, 'Sentinel-1 VH (dB)', false);
Map.addLayer(permanente.selfMask().clip(ecuador), {palette: ['1f4e79']}, 'Agua permanente (JRC)');
Map.addLayer(agua.clip(ecuador), {palette: ['00e5ff']}, 'Agua estancada ' + inicio + ' a ' + fin);
Map.addLayer(ee.Image().paint(provincias, 0, 1), {palette: ['ffffff']}, 'Provincias');
