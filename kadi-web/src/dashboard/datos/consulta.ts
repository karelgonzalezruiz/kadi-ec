import { useCallback, useEffect, useState } from 'react'

// Consultas a la API del dashboard: una sola petición por ruta mientras dure la sesión (caché en memoria).

const cache = new Map<string, Promise<unknown>>()

export class ErrorApi extends Error {
  estado: number
  constructor(estado: number, mensaje: string) {
    super(mensaje)
    this.estado = estado
  }
}

/** Pide una ruta de la API y devuelve el JSON; los errores traen el detalle de Problem Details si lo hay. */
export async function pedirJson<T>(ruta: string, init?: RequestInit): Promise<T> {
  const r = await fetch(ruta, init)
  if (!r.ok) {
    let detalle = `La API respondió ${r.status}`
    try {
      const p = await r.json() as { detail?: string }
      if (p.detail) detalle = p.detail
    } catch { /* sin cuerpo JSON */ }
    throw new ErrorApi(r.status, detalle)
  }
  return r.json() as Promise<T>
}

export function consultar<T>(ruta: string): Promise<T> {
  let p = cache.get(ruta) as Promise<T> | undefined
  if (!p) {
    p = pedirJson<T>(ruta)
    cache.set(ruta, p)
    p.catch(() => cache.delete(ruta))
  }
  return p
}

export interface Consulta<T> {
  datos: T | undefined
  error: Error | undefined
  cargando: boolean
  reintentar: () => void
}

/** Datos de una ruta de la API (null: todavía no se sabe qué pedir). */
export function useConsulta<T>(ruta: string | null): Consulta<T> {
  const [estado, setEstado] = useState<{ ruta: string | null; datos?: T; error?: Error }>({ ruta: null })
  const [intento, setIntento] = useState(0)

  useEffect(() => {
    if (!ruta) return
    let vigente = true
    consultar<T>(ruta).then(
      datos => { if (vigente) setEstado({ ruta, datos }) },
      error => { if (vigente) setEstado({ ruta, error }) },
    )
    return () => { vigente = false }
  }, [ruta, intento])

  const reintentar = useCallback(() => {
    if (ruta) cache.delete(ruta)
    setEstado({ ruta: null })
    setIntento(i => i + 1)
  }, [ruta])

  const vigente = estado.ruta === ruta
  return {
    datos: vigente ? estado.datos : undefined,
    error: vigente ? estado.error : undefined,
    cargando: !!ruta && (!vigente || (!estado.datos && !estado.error)),
    reintentar,
  }
}
