import { afterEach, describe, expect, it, vi } from 'vitest'
import { cargarDatosLanding } from './api'
import respaldo from './respaldo.json'

/** fetch falso que responde según la ruta pedida, con una copia del respaldo modificable. */
function apiFalsa(cambio: (datos: typeof respaldo) => void = () => {}) {
  const datos = structuredClone(respaldo)
  cambio(datos)
  return (async (url: string) => {
    const u = new URL(url, 'http://kadi')
    const h = u.searchParams.get('horizonte')
    const cuerpo = u.pathname === '/api/series' ? datos.detalle.serie
      : u.pathname === '/api/explicacion' ? { aportes: datos.detalle.aportes }
      : u.pathname === '/api/riesgo' && h && h !== '3'
      ? datos.riesgo.dengue.map(f => f.cod_provincia === datos.detalle.cod_provincia ? { ...f, probabilidad: Number(h) / 10 } : f)
      : u.pathname === '/api/riesgo'
      ? datos.riesgo[u.searchParams.get('enfermedad') as 'dengue' | 'leptospirosis']
      : u.pathname === '/api/provincias' ? datos.provincias
        : u.pathname === '/api/estado' ? datos.estado
          : u.pathname === '/api/metricas' ? datos.metricas : null
    return cuerpo === null ? new Response('', { status: 404 }) : Response.json(cuerpo)
  }) as unknown as typeof fetch
}

afterEach(() => vi.useRealTimers())

describe('datos de la landing', () => {
  it('usa la API si responde', async () => {
    const d = await cargarDatosLanding({ fetch: apiFalsa(x => { x.riesgo.dengue[0].probabilidad = 0.4242 }) })
    expect(d.respaldo).toBe(false)
    expect(d.riesgo.dengue[0].probabilidad).toBe(0.4242)
    expect(d.riesgo.leptospirosis).toHaveLength(24)
  })

  it('trae la serie y las probabilidades a 2, 3 y 4 semanas de la provincia con más riesgo', async () => {
    const d = await cargarDatosLanding({ fetch: apiFalsa() })
    expect(d.detalle.cod_provincia).toBe(d.riesgo.dengue[0].cod_provincia)
    expect(d.detalle.serie.length).toBeGreaterThan(20)
    expect(d.detalle.probabilidades.map(p => p.horizonte)).toEqual([2, 3, 4])
    expect(d.detalle.probabilidades[0].probabilidad).toBe(0.2)
    expect(d.detalle.probabilidades[2].probabilidad).toBe(0.4)
    expect(d.detalle.aportes.length).toBeGreaterThan(20)
  })

  it('usa el respaldo si la API tarda más de 3 s', async () => {
    vi.useFakeTimers()
    const lento = (() => new Promise<Response>(r => setTimeout(() => r(Response.json([])), 5000))) as unknown as typeof fetch
    const p = cargarDatosLanding({ fetch: lento })
    await vi.advanceTimersByTimeAsync(3001)
    const d = await p
    expect(d.respaldo).toBe(true)
    expect(d.riesgo.dengue).toHaveLength(24)
    expect(d.provincias.features).toHaveLength(24)
    expect(d.detalle.serie.length).toBeGreaterThan(20)
  })

  it('usa el respaldo si alguna llamada falla', async () => {
    const roto = apiFalsa()
    const conError = (async (url: string) =>
      url.includes('metricas') ? new Response('', { status: 500 }) : roto(url)) as unknown as typeof fetch
    const d = await cargarDatosLanding({ fetch: conError })
    expect(d.respaldo).toBe(true)
    expect(d.metricas.length).toBeGreaterThan(0)
  })

  it('usa el respaldo si la API está caída', async () => {
    const caida = (async () => { throw new TypeError('Failed to fetch') }) as unknown as typeof fetch
    expect((await cargarDatosLanding({ fetch: caida })).respaldo).toBe(true)
  })

  it('escribe la fecha de los datos en español', async () => {
    const d = await cargarDatosLanding({ fetch: apiFalsa(x => { x.estado.ultima_semana_datos.fin = '2026-12-05' }) })
    expect(d.fechaDatos).toBe('5 de diciembre de 2026')
  })
})
