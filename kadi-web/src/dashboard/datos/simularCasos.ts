import type { Explicacion, Nivel } from './tipos'

/** Lo que mueve el modelo de leptospirosis: casos recientes y tiempo desde el último brote. */
export interface EscenarioCasos { casos: number; casosAntes: number; semanasSinBrote: number }

const VARIABLES: [string, keyof EscenarioCasos, (v: number) => number][] = [
  ['log_casos', 'casos', Math.log1p],
  ['log_casos_lag1', 'casosAntes', Math.log1p],
  ['semanas_desde_brote', 'semanasSinBrote', v => v],
]

const valor = (e: Explicacion, variable: string) => e.aportes.find(a => a.variable === variable)?.valor ?? 0

/** El escenario de partida: lo que de verdad pasó esa semana. */
export const casosReales = (e: Explicacion): EscenarioCasos => ({
  casos: Math.round(valor(e, 'casos')),
  casosAntes: Math.round(valor(e, 'casos_lag1')),
  semanasSinBrote: Math.round(valor(e, 'semanas_desde_brote')),
})

export const nivelDe = (p: number, umbralAlto = 0.5): Nivel => p >= umbralAlto ? 'alto' : p >= 0.15 ? 'medio' : 'bajo'

/**
 * Riesgo con otros casos. El modelo es una regresión logística y la API entrega el aporte de cada variable
 * (coeficiente · (valor − promedio)): de ahí sale el coeficiente y, con él, cuánto se mueve la probabilidad.
 */
export function simularCasos(e: Explicacion, esc: EscenarioCasos): { probabilidad: number; nivel: Nivel } {
  const reales = casosReales(e)
  let z = Math.log(e.probabilidad / (1 - e.probabilidad))
  for (const [nombre, campo, escala] of VARIABLES) {
    const a = e.aportes.find(x => x.variable === nombre)
    if (!a || a.valor === a.promedio) continue
    z += (a.aporte / (a.valor - a.promedio)) * (escala(esc[campo]) - escala(reales[campo]))
  }
  const probabilidad = 1 / (1 + Math.exp(-z))
  return { probabilidad, nivel: nivelDe(probabilidad, e.umbral) }
}
