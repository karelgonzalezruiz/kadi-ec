import type { Anillo, ProvinciasGeo } from '../../datos/tipos'

export interface Punto {
  /** Grados desde el borde oeste de la caja */
  x: number
  /** Grados desde el borde norte de la caja (hacia abajo, como en SVG) */
  y: number
  cod: string
}

interface Opciones {
  /** Separación de la cuadrícula, en grados */
  paso: number
  excluir?: string[]
  solo?: string[]
  /** [oeste, sur, este, norte]; por defecto, la caja de las provincias incluidas */
  caja?: Caja
}

/** Par/impar: ¿el punto está dentro del anillo? */
function dentroDeAnillo(lon: number, lat: number, anillo: Anillo): boolean {
  let dentro = false
  for (let i = 0, j = anillo.length - 1; i < anillo.length; j = i++) {
    const [xi, yi] = anillo[i]
    const [xj, yj] = anillo[j]
    if ((yi > lat) !== (yj > lat) && lon < ((xj - xi) * (lat - yi)) / (yj - yi) + xi) dentro = !dentro
  }
  return dentro
}

/** Cada provincia como lista de polígonos (anillo exterior + huecos) y su caja, para descartar rápido. */
function preparar(geo: ProvinciasGeo, opciones: Opciones) {
  return geo.features
    .filter(f => !opciones.excluir?.includes(f.properties.cod_provincia))
    .filter(f => !opciones.solo || opciones.solo.includes(f.properties.cod_provincia))
    .map(f => {
      const poligonos = f.geometry.type === 'MultiPolygon' ? f.geometry.coordinates : [f.geometry.coordinates]
      const exteriores = poligonos.flatMap(p => p[0])
      const lons = exteriores.map(c => c[0])
      const lats = exteriores.map(c => c[1])
      return {
        cod: f.properties.cod_provincia,
        poligonos,
        caja: [Math.min(...lons), Math.min(...lats), Math.max(...lons), Math.max(...lats)] as const,
      }
    })
}

type Caja = [number, number, number, number]

function unir(provincias: ReturnType<typeof preparar>): Caja {
  return [
    Math.min(...provincias.map(p => p.caja[0])), Math.min(...provincias.map(p => p.caja[1])),
    Math.max(...provincias.map(p => p.caja[2])), Math.max(...provincias.map(p => p.caja[3])),
  ]
}

/** Caja [oeste, sur, este, norte] que usa rasterizar con estas opciones. */
export function cajaDe(geo: ProvinciasGeo, opciones: Omit<Opciones, 'paso'>): Caja {
  return opciones.caja ?? unir(preparar(geo, { ...opciones, paso: 1 }))
}

/** Convierte las provincias en una cuadrícula regular de puntos; cada punto lleva el código de su provincia. */
export function rasterizar(geo: ProvinciasGeo, opciones: Opciones): Punto[] {
  const provincias = preparar(geo, opciones)
  const [oeste, sur, este, norte] = opciones.caja ?? unir(provincias)
  const { paso } = opciones
  const puntos: Punto[] = []
  for (let fila = 0; norte - (fila + 0.5) * paso > sur; fila++) {
    const lat = norte - (fila + 0.5) * paso
    for (let col = 0; oeste + (col + 0.5) * paso < este; col++) {
      const lon = oeste + (col + 0.5) * paso
      const provincia = provincias.find(p =>
        lon >= p.caja[0] && lon <= p.caja[2] && lat >= p.caja[1] && lat <= p.caja[3] &&
        p.poligonos.some(([exterior, ...huecos]) =>
          dentroDeAnillo(lon, lat, exterior) && !huecos.some(h => dentroDeAnillo(lon, lat, h))))
      if (provincia) puntos.push({ x: (col + 0.5) * paso, y: (fila + 0.5) * paso, cod: provincia.cod })
    }
  }
  return puntos
}
