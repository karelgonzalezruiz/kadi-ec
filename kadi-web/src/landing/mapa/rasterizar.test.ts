import { describe, expect, it } from 'vitest'
import type { Anillo, ProvinciasGeo } from '../../datos/tipos'
import { cajaDe, rasterizar } from './rasterizar'

/** GeoJSON mínimo: una provincia por polígono, con un hueco opcional. */
function geoDe(provincias: { cod: string; anillo: Anillo; hueco?: Anillo }[]): ProvinciasGeo {
  return {
    type: 'FeatureCollection',
    features: provincias.map(p => ({
      type: 'Feature',
      properties: { cod_provincia: p.cod, provincia: p.cod, region: 'costa', poblacion: 1, area_km2: 1, densidad_hab_km2: 1, lat: 0, lon: 0 },
      geometry: { type: 'MultiPolygon', coordinates: [p.hueco ? [p.anillo, p.hueco] : [p.anillo]] },
    })),
  }
}

const cuadrado = (x: number, y: number, lado: number): Anillo =>
  [[x, y], [x + lado, y], [x + lado, y + lado], [x, y + lado], [x, y]]

describe('rasterizar provincias en puntos', () => {
  it('pone un punto en cada celda de la cuadrícula que cae dentro', () => {
    const puntos = rasterizar(geoDe([{ cod: '01', anillo: cuadrado(0, 0, 1) }]), { paso: 0.25 })
    expect(puntos).toHaveLength(16)
    expect(puntos.every(p => p.cod === '01')).toBe(true)
  })

  it('respeta los huecos de los polígonos', () => {
    const geo = geoDe([{ cod: '02', anillo: cuadrado(0, 0, 2), hueco: cuadrado(0.5, 0.5, 1) }])
    expect(rasterizar(geo, { paso: 0.5 })).toHaveLength(12)
  })

  it('asigna cada punto a la provincia que lo contiene', () => {
    const geo = geoDe([{ cod: '01', anillo: cuadrado(0, 0, 1) }, { cod: '03', anillo: cuadrado(1, 0, 1) }])
    const puntos = rasterizar(geo, { paso: 0.5 })
    expect(puntos.filter(p => p.cod === '01')).toHaveLength(4)
    expect(puntos.filter(p => p.cod === '03')).toHaveLength(4)
    expect(puntos.filter(p => p.cod === '03').every(p => p.x > 1)).toBe(true)
  })

  it('deja fuera o toma solo las provincias pedidas', () => {
    const geo = geoDe([{ cod: '01', anillo: cuadrado(0, 0, 1) }, { cod: '20', anillo: cuadrado(5, 5, 1) }])
    expect(rasterizar(geo, { paso: 0.5, excluir: ['20'] }).some(p => p.cod === '20')).toBe(false)
    expect(rasterizar(geo, { paso: 0.5, solo: ['20'] }).every(p => p.cod === '20')).toBe(true)
  })

  it('mide x desde el oeste e y desde el norte de la caja', () => {
    const puntos = rasterizar(geoDe([{ cod: '01', anillo: cuadrado(10, 20, 1) }]), { paso: 0.5 })
    const noroeste = puntos.find(p => p.x < 0.5 && p.y < 0.5)
    expect(noroeste).toEqual({ x: 0.25, y: 0.25, cod: '01' })
  })

  it('da la caja de las provincias incluidas', () => {
    const geo = geoDe([{ cod: '01', anillo: cuadrado(10, 20, 1) }, { cod: '20', anillo: cuadrado(-90, 0, 2) }])
    expect(cajaDe(geo, { excluir: ['20'] })).toEqual([10, 20, 11, 21])
    expect(cajaDe(geo, { solo: ['20'] })).toEqual([-90, 0, -88, 2])
  })
})
