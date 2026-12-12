import { type RefObject, useEffect, useState } from 'react'
import type { Nivel } from '../datos/tipos'

/** Colores puros (Apple, modo oscuro). */
export const COLOR = {
  rojo: '#FF453A',
  amarillo: '#FFD60A',
  verde: '#32D74B',
  azul: '#0A84FF',
  cian: '#64D2FF',
  blanco: '#FFFFFF',
  gris: '#A1A1A1',
  grisApagado: '#6B6B6B',
  linea: 'rgb(255 255 255 / 0.08)',
} as const

export const COLOR_NIVEL: Record<Nivel, string> = { alto: COLOR.rojo, medio: COLOR.amarillo, bajo: COLOR.verde }
export const NOMBRE_NIVEL: Record<Nivel, string> = { alto: 'Alto', medio: 'Medio', bajo: 'Bajo' }
export const NIVELES: Nivel[] = ['alto', 'medio', 'bajo']

export const NOMBRE_REGION: Record<string, string> = { costa: 'Costa', sierra: 'Sierra', amazonia: 'Amazonía', insular: 'Galápagos' }

/** Ancho y alto de un elemento, al día con ResizeObserver. */
export function useTamano<T extends HTMLElement>(ref: RefObject<T | null>) {
  const [tamano, setTamano] = useState({ ancho: 0, alto: 0 })
  useEffect(() => {
    const el = ref.current
    if (!el) return
    const obs = new ResizeObserver(([e]) => {
      const { width, height } = e.contentRect
      setTamano(t => (t.ancho === Math.round(width) && t.alto === Math.round(height)) ? t : { ancho: Math.round(width), alto: Math.round(height) })
    })
    obs.observe(el)
    return () => obs.disconnect()
  }, [ref])
  return tamano
}

/** 9 832 145 → "9,8 M"; 412 300 → "412 mil". */
export function habitantes(n: number): string {
  if (n >= 1e6) return `${(n / 1e6).toFixed(1).replace('.', ',')} M`
  if (n >= 1e3) return `${Math.round(n / 1e3)} mil`
  return String(n)
}

/** Hace cuánto pasó un instante ISO, en palabras cortas. */
export function haceCuanto(iso: string | null | undefined, ahora = Date.now()): string {
  if (!iso) return 'sin datos'
  const s = Math.max(0, (ahora - new Date(iso).getTime()) / 1000)
  if (s < 60) return 'hace segundos'
  if (s < 3600) return `hace ${Math.round(s / 60)} min`
  if (s < 86400) return `hace ${Math.round(s / 3600)} h`
  const d = Math.round(s / 86400)
  return `hace ${d} ${d === 1 ? 'día' : 'días'}`
}
