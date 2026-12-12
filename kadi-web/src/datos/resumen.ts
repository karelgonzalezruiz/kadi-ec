import { rangoSemana, semanaPronostico } from './semanas'
import type { Enfermedad, RiesgoProvincia } from './tipos'

export interface ResumenSemana {
  altos: RiesgoProvincia[]
  medios: RiesgoProvincia[]
  top: (n: number) => RiesgoProvincia[]
  /** Semana pronosticada: "del 20 al 26 de diciembre de 2026" */
  rango: string
  /** "6 provincias en riesgo alto" / "1 provincia…" / "ninguna provincia en riesgo alto" */
  frase: string
}

/** La última semana con datos entre las dos enfermedades: la del boletín (como ServicioBoletin en la API). */
export function ultimaSemana(riesgo: Record<Enfermedad, RiesgoProvincia[]>): { anio: number; semana: number } | null {
  return [riesgo.dengue[0], riesgo.leptospirosis[0]].filter(r => r !== undefined)
    .reduce<RiesgoProvincia | null>((m, r) => m && m.anio * 100 + m.semana >= r.anio * 100 + r.semana ? m : r, null)
}

export function resumenSemana(riesgos: RiesgoProvincia[]): ResumenSemana {
  const ordenadas = [...riesgos].sort((a, b) => a.ranking - b.ranking)
  const altos = ordenadas.filter(r => r.nivel === 'alto')
  const medios = ordenadas.filter(r => r.nivel === 'medio')
  const primera = ordenadas[0]
  const rango = primera ? rangoSemana(semanaPronostico(primera.anio, primera.semana, primera.horizonte).inicio) : ''
  const frase = altos.length === 0 ? 'ninguna provincia en riesgo alto'
    : `${altos.length} ${altos.length === 1 ? 'provincia' : 'provincias'} en riesgo alto`
  return { altos, medios, top: n => ordenadas.slice(0, n), rango, frase }
}
