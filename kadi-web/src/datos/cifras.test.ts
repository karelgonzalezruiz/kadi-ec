import { describe, expect, it } from 'vitest'
import { cortesFuentes, metricaPrincipal, registrosAnalizados } from './cifras'
import respaldo from './respaldo.json'
import type { Metrica, RiesgoProvincia } from './tipos'

const metrica = (m: Partial<Metrica>): Metrica => ({
  enfermedad: 'dengue', horizonte: 3, modelo: 'gbt', conjunto: 'prueba', ganador: false, umbral: 0.15, recall: 0.5,
  precision: 0.5, f1: 0.5, f2: 0.5, auc_roc: 0.5, auc_pr: 0.5, episodios: 1, detectados: 1, anticipacion_semanas: 1, ...m,
})

describe('cifras de la landing', () => {
  it('toma el modelo ganador de dengue a 3 semanas en el conjunto de prueba', () => {
    const m = metricaPrincipal([
      metrica({ ganador: true, conjunto: 'validacion', recall: 0.1 }),
      metrica({ ganador: true, horizonte: 2, recall: 0.2 }),
      metrica({ ganador: false, recall: 0.3 }),
      metrica({ ganador: true, recall: 0.757, auc_roc: 0.872 }),
    ])
    expect(m?.recall).toBe(0.757)
    expect(m?.auc_roc).toBe(0.872)
  })

  it('cuenta las semanas por provincia y enfermedad desde 2020', () => {
    const fila = (anio: number, semana: number) => ({ anio, semana }) as RiesgoProvincia
    const veinticuatro = (anio: number, semana: number) => Array.from({ length: 24 }, () => fila(anio, semana))
    expect(registrosAnalizados({ dengue: veinticuatro(2026, 48), leptospirosis: veinticuatro(2026, 47) })).toBe(17352)
    expect(registrosAnalizados({ dengue: veinticuatro(2020, 1), leptospirosis: [] })).toBe(24)
  })

  it('con el respaldo da las cifras del informe', () => {
    const m = metricaPrincipal(respaldo.metricas as Metrica[])
    expect(m && Math.round(m.recall * 100)).toBe(76)
    expect(m && Math.round(m.auc_roc * 100) / 100).toBe(0.87)
  })
})

describe('cortes de las fuentes', () => {
  it('salen de la última semana con datos, no de fechas fijas', () => {
    const c = cortesFuentes({ anio: 2026, semana: 49, idx: 415, inicio: '2026-12-06', fin: '2026-12-12' })
    expect(c.MSP).toBe('Hasta el 12 dic 2026')
    expect(c.CHIRPS).toBe('Hasta el 12 dic 2026')
    expect(c['S-1']).toBe('Hasta el 12 dic 2026')
    expect(c.METEO).toBe('Semana del 6 dic 2026')
  })
})
