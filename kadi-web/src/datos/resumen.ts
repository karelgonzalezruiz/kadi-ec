import { rangoSemana, semanaPronostico } from './semanas'
import type { DetalleProvincia, Enfermedad, RiesgoProvincia } from './tipos'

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

const TEMAS: [nombre: string, variables: RegExp][] = [
  ['Época del año', /_semana$/],
  ['Brotes recientes', /^(brote|semanas_desde_brote)/],
  ['Provincias vecinas', /^vecinos/],
  ['Casos recientes', /^(casos|log_casos|tasa|razon|tendencia)/],
  ['Lluvia y clima', /^(lluvia|agua|temp_|humedad)/],
]

/**
 * Cuánto empuja el riesgo cada tema, de mayor a menor. Suma las variables del modelo por tema igual que Razones en la
 * API: por separado, las del clima aportan casi cero y su signo confunde. La densidad no cuenta: no cambia por semana.
 */
export function temasDelRiesgo(aportes: DetalleProvincia['aportes']): { nombre: string; aporte: number }[] {
  const suma = new Map(TEMAS.map(([nombre]) => [nombre, 0]))
  for (const { variable, aporte } of aportes) {
    const tema = TEMAS.find(([, variables]) => variables.test(variable))?.[0]
    if (tema) suma.set(tema, suma.get(tema)! + aporte)
  }
  return [...suma].map(([nombre, aporte]) => ({ nombre, aporte })).sort((a, b) => Math.abs(b.aporte) - Math.abs(a.aporte))
}

/**
 * Promedio de casos por semana en cada mes («2026-11»). Es promedio y no suma porque hay meses de 4 y de 5 semanas y el
 * último suele ir incompleto. Cada semana cuenta en el mes de su miércoles; el mes está en brote si lo estuvo al menos
 * la mitad de sus semanas.
 */
export function casosPorMes(serie: DetalleProvincia['serie']): { mes: string; porSemana: number; enBrote: boolean }[] {
  const meses = new Map<string, DetalleProvincia['serie']>()
  for (const p of serie) {
    const dia = new Date(p.inicio + 'T00:00:00Z')
    dia.setUTCDate(dia.getUTCDate() + 3)
    const mes = dia.toISOString().slice(0, 7)
    meses.set(mes, [...(meses.get(mes) ?? []), p])
  }
  return [...meses].map(([mes, semanas]) => ({
    mes,
    porSemana: semanas.reduce((s, p) => s + p.casos, 0) / semanas.length,
    enBrote: semanas.filter(p => p.casos > p.umbral && p.casos >= 2).length * 2 >= semanas.length,
  }))
}
