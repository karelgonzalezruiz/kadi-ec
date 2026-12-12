import { describe, expect, it } from 'vitest'
import { casosReales, simularCasos } from './simularCasos'
import type { Aporte, Explicacion } from './tipos'

const COEF = { log_casos: 0.1991, log_casos_lag1: 0.1117, semanas_desde_brote: -0.027 }
const PROMEDIO = { log_casos: 0.19, log_casos_lag1: 0.19, semanas_desde_brote: 38.57 }

/** Una provincia evaluada con el mismo modelo lineal que usa la API. */
function provincia(casos: number, antes: number, semanas: number): Explicacion {
  const valores = { log_casos: Math.log1p(casos), log_casos_lag1: Math.log1p(antes), semanas_desde_brote: semanas }
  const aportes: Aporte[] = (Object.keys(COEF) as (keyof typeof COEF)[]).map(v => ({
    variable: v, descripcion: v, valor: valores[v], promedio: PROMEDIO[v], aporte: COEF[v] * (valores[v] - PROMEDIO[v]),
  }))
  const z = -2.86 + aportes.reduce((t, a) => t + a.aporte, 0)
  aportes.push({ variable: 'casos', descripcion: '', valor: casos, promedio: 0.44, aporte: 0 }, { variable: 'casos_lag1', descripcion: '', valor: antes, promedio: 0.44, aporte: 0 })
  return { enfermedad: 'leptospirosis', horizonte: 4, cod_provincia: '13', provincia: 'Manabí', anio: 2026, semana: 47, probabilidad: 1 / (1 + Math.exp(-z)), nivel: 'medio', umbral: 0.5, aportes }
}

describe('simularCasos', () => {
  it('con los casos reales devuelve el pronóstico tal cual', () => {
    const e = provincia(6, 4, 3)
    expect(casosReales(e)).toEqual({ casos: 6, casosAntes: 4, semanasSinBrote: 3 })
    expect(simularCasos(e, casosReales(e)).probabilidad).toBeCloseTo(e.probabilidad, 10)
  })

  it('da lo mismo que evaluar el modelo con esos valores', () => {
    const r = simularCasos(provincia(0, 0, 52), { casos: 20, casosAntes: 20, semanasSinBrote: 1 })
    expect(r.probabilidad).toBeCloseTo(provincia(20, 20, 1).probabilidad, 8)
  })

  it('un brote reciente sube el riesgo y un año sin brotes lo baja', () => {
    const e = provincia(6, 4, 20)
    expect(simularCasos(e, { casos: 6, casosAntes: 4, semanasSinBrote: 1 }).probabilidad).toBeGreaterThan(e.probabilidad)
    expect(simularCasos(e, { casos: 6, casosAntes: 4, semanasSinBrote: 52 }).probabilidad).toBeLessThan(e.probabilidad)
  })
})
