import { useEffect, useState } from 'react'
import { fecha } from './semanas'
import type { DatosLanding, DetalleProvincia, Estado, Metrica, PesoVariable, ProvinciasGeo, PuntoSerie, RiesgoProvincia } from './tipos'

type Copia = Omit<DatosLanding, 'respaldo' | 'fechaDatos'>

interface Opciones {
  fetch?: typeof fetch
  /** Tiempo máximo para que respondan todas las llamadas; luego se usa el respaldo. */
  limiteMs?: number
}

function completar(copia: Copia, respaldo: boolean): DatosLanding {
  const fin = new Date(copia.estado.ultima_semana_datos.fin + 'T00:00:00Z')
  return { ...copia, respaldo, fechaDatos: fecha(fin) }
}

const HORIZONTES = [2, 3, 4]

async function deLaApi(pedir: typeof fetch, senal: AbortSignal): Promise<Copia> {
  const json = async <T,>(ruta: string): Promise<T> => {
    const r = await pedir(ruta, { signal: senal })
    if (!r.ok) throw new Error(`${ruta} respondió ${r.status}`)
    return r.json() as Promise<T>
  }
  const [dengue, leptospirosis, provincias, estado, metricas, pesos] = await Promise.all([
    json<RiesgoProvincia[]>('/api/riesgo?enfermedad=dengue'),
    json<RiesgoProvincia[]>('/api/riesgo?enfermedad=leptospirosis'),
    json<ProvinciasGeo>('/api/provincias'),
    json<Estado>('/api/estado'),
    json<Metrica[]>('/api/metricas'),
    json<PesoVariable[]>('/api/modelos/pesos?enfermedad=dengue'),
  ])
  if (dengue.length === 0 || leptospirosis.length === 0) throw new Error('la API no tiene predicciones')

  // La provincia con más riesgo de dengue: sus casos desde 2020 y su riesgo a 2, 3 y 4 semanas.
  const top = dengue[0]
  const [serie, ...porHorizonte] = await Promise.all([
    json<PuntoSerie[]>(`/api/series?enfermedad=dengue&horizonte=${top.horizonte}&provincia=${top.cod_provincia}&desde=2020-01`),
    ...HORIZONTES.map(h => json<RiesgoProvincia[]>(`/api/riesgo?enfermedad=dengue&horizonte=${h}`)),
  ])
  const detalle: DetalleProvincia = {
    cod_provincia: top.cod_provincia,
    provincia: top.provincia,
    serie: serie.map(({ inicio, casos, umbral, probabilidad }) => ({ inicio, casos, umbral, probabilidad })),
    probabilidades: HORIZONTES.map((horizonte, i) => ({
      horizonte,
      probabilidad: porHorizonte[i].find(f => f.cod_provincia === top.cod_provincia)?.probabilidad ?? null,
    })),
  }
  return { riesgo: { dengue, leptospirosis }, provincias, estado, metricas, pesos, detalle }
}

async function respaldo(): Promise<DatosLanding> {
  const copia = (await import('./respaldo.json')).default as unknown as Copia
  return completar(copia, true)
}

/** Pide a la API lo que muestra la landing; si algo falla o tarda más del límite, devuelve la copia guardada. */
export async function cargarDatosLanding({ fetch: pedir = fetch, limiteMs = 3000 }: Opciones = {}): Promise<DatosLanding> {
  const control = new AbortController()
  let reloj: ReturnType<typeof setTimeout> | undefined
  const vencido = new Promise<never>((_, rechazar) => {
    reloj = setTimeout(() => { control.abort(); rechazar(new Error('la API tardó demasiado')) }, limiteMs)
  })
  try {
    return completar(await Promise.race([deLaApi(pedir, control.signal), vencido]), false)
  } catch {
    return respaldo()
  } finally {
    clearTimeout(reloj)
  }
}

let enCurso: Promise<DatosLanding> | null = null

/** Datos compartidos por todas las secciones (una sola carga); null mientras llegan. */
export function useDatosLanding(): DatosLanding | null {
  const [datos, setDatos] = useState<DatosLanding | null>(null)
  useEffect(() => {
    let vigente = true
    enCurso ??= cargarDatosLanding()
    enCurso.then(d => { if (vigente) setDatos(d) })
    return () => { vigente = false }
  }, [])
  return datos
}
