import { inicioSemana } from './semanas'
import type { Enfermedad, Metrica, RiesgoProvincia, Semana } from './tipos'

const MESES_CORTOS = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'sep', 'oct', 'nov', 'dic']

/** "2026-12-05" → "5 dic 2026". */
function fechaCorta(iso: string): string {
  const [a, m, d] = iso.split('-').map(Number)
  return `${d} ${MESES_CORTOS[m - 1]} ${a}`
}

/**
 * Hasta dónde llega cada fuente, según la última semana con datos. Gacetas, radar y lluvia cubren la semana
 * entera; Open-Meteo llega con unos días de retraso, así que se nombra la semana y no el día.
 */
export function cortesFuentes(s: Semana): Record<'MSP' | 'S-1' | 'CHIRPS' | 'METEO', string> {
  const hasta = `Hasta el ${fechaCorta(s.fin)}`
  return { MSP: hasta, 'S-1': hasta, CHIRPS: hasta, METEO: `Semana del ${fechaCorta(s.inicio)}` }
}

/** Modelo que se reporta en la landing: el ganador de dengue a 3 semanas, medido en el conjunto de prueba. */
export function metricaPrincipal(metricas: Metrica[]): Metrica | undefined {
  return metricas.find(m => m.enfermedad === 'dengue' && m.horizonte === 3 && m.conjunto === 'prueba' && m.ganador)
}

const SEMANA_MS = 7 * 86_400_000

/** Filas de semana × provincia × enfermedad desde la semana 1 de 2020 hasta la última con datos de cada enfermedad. */
export function registrosAnalizados(riesgo: Record<Enfermedad, RiesgoProvincia[]>): number {
  const origen = inicioSemana(2020, 1).getTime()
  return Object.values(riesgo).reduce((total, filas) => {
    if (filas.length === 0) return total
    const semanas = Math.round((inicioSemana(filas[0].anio, filas[0].semana).getTime() - origen) / SEMANA_MS) + 1
    return total + semanas * filas.length
  }, 0)
}
