import { inicioSemana } from './semanas'
import type { Enfermedad, Metrica, RiesgoProvincia } from './tipos'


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
