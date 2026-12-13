import { describe, expect, it } from 'vitest'
import { avisoAtraso, casosPorAnio, curvaPronostico, resumenSemana, temasDelModelo, ultimaSemana } from './resumen'
import type { Nivel, RiesgoProvincia } from './tipos'

function fila(ranking: number, nivel: Nivel, anio = 2026, semana = 48, horizonte = 3): RiesgoProvincia {
  return {
    cod_provincia: String(ranking).padStart(2, '0'), provincia: `Provincia ${ranking}`, region: 'costa',
    anio, semana, horizonte, probabilidad: nivel === 'alto' ? 0.8 : nivel === 'medio' ? 0.3 : 0.05,
    nivel, ranking, brote_real: null, casos: 10, tasa100k: 1, umbral: 5, lluvia_mm: 10, agua_estancada_pct: 1,
  }
}

const filas = (niveles: Nivel[], anio?: number, semana?: number, horizonte?: number) =>
  niveles.map((n, i) => fila(i + 1, n, anio, semana, horizonte))

describe('resumen de la semana', () => {
  it('las dos enfermedades apuntan a la misma semana', () => {
    expect(resumenSemana(filas(['alto', 'bajo'], 2026, 48, 3)).rango).toBe('del 20 al 26 de diciembre de 2026')
    expect(resumenSemana(filas(['medio', 'bajo'], 2026, 47, 4)).rango).toBe('del 20 al 26 de diciembre de 2026')
  })

  it('el boletín es de la última semana entre las dos enfermedades, también al cambiar de año', () => {
    expect(ultimaSemana({ dengue: filas(['alto'], 2026, 48), leptospirosis: filas(['bajo'], 2026, 47) })).toMatchObject({ anio: 2026, semana: 48 })
    expect(ultimaSemana({ dengue: filas(['alto'], 2026, 52), leptospirosis: filas(['bajo'], 2027, 1) })).toMatchObject({ anio: 2027, semana: 1 })
  })

  it('la carátula avisa solo si una enfermedad va atrasada', () => {
    expect(avisoAtraso({ dengue: filas(['alto'], 2026, 48), leptospirosis: filas(['bajo'], 2026, 47) })).toBe('Leptospirosis: datos hasta el 28 de noviembre')
    expect(avisoAtraso({ dengue: filas(['alto'], 2026, 48), leptospirosis: filas(['bajo'], 2026, 48) })).toBeUndefined()
  })

  it('sin provincias en alto lo dice en palabras', () => {
    expect(resumenSemana(filas(['medio', 'bajo', 'bajo'])).frase).toBe('ninguna provincia en riesgo alto')
  })

  it('cuenta las provincias en alto en singular y plural', () => {
    expect(resumenSemana(filas(['alto', 'alto', 'alto', 'alto', 'alto', 'alto', 'medio'])).frase).toBe('6 provincias en riesgo alto')
    expect(resumenSemana(filas(['alto', 'medio'])).frase).toBe('1 provincia en riesgo alto')
  })

  it('separa altos y medios y da el top por ranking', () => {
    const r = resumenSemana([fila(3, 'bajo'), fila(1, 'alto'), fila(2, 'medio')])
    expect(r.altos.map(f => f.ranking)).toEqual([1])
    expect(r.medios.map(f => f.ranking)).toEqual([2])
    expect(r.top(2).map(f => f.ranking)).toEqual([1, 2])
  })
})

describe('qué pesa en el pronóstico', () => {
  it('suma las variables por tema, de mayor a menor, sin perder ninguna', () => {
    const temas = temasDelModelo([
      { variable: 'semanas_desde_brote', peso: 0.2 }, { variable: 'brote_lag1', peso: 0.15 }, { variable: 'razon_umbral', peso: 0.3 },
      { variable: 'humedad_media_pct', peso: 0.05 }, { variable: 'lluvia_mm', peso: 0.15 }, { variable: 'vecinos_tasa_lag1', peso: 0.1 },
      { variable: 'cos_semana', peso: 0.02 }, { variable: 'densidad_hab_km2', peso: 0.03 },
    ])
    expect(temas.map(t => t.nombre)).toEqual(['Brotes recientes', 'Casos recientes', 'Lluvia y clima', 'Provincias vecinas', 'Época y población'])
    expect(temas[0].peso).toBeCloseTo(0.35)
    expect(temas.reduce((s, t) => s + t.peso, 0)).toBeCloseTo(1)
  })
})

describe('historial por año', () => {
  it('cada semana cuenta en su año epidemiológico, aunque empiece en el anterior', () => {
    const semana = (inicio: string, casos: number) => ({ inicio, casos, umbral: 5, probabilidad: null })
    expect(casosPorAnio([semana('2019-12-29', 10), semana('2020-12-27', 30.4), semana('2021-01-03', 7)]))
      .toEqual([{ anio: 2020, casos: 40 }, { anio: 2021, casos: 7 }])
  })
})

describe('curva del pronóstico', () => {
  it('pone cada probabilidad en la semana de la que habla: las últimas tres ya son futuro', () => {
    const serie = [null, 0.1, 0.2, 0.3, 0.4, 0.5, 0.6].map(probabilidad => ({ inicio: '2026-01-04', casos: 1, umbral: 5, probabilidad }))
    const c = curvaPronostico({ cod_provincia: '09', provincia: 'Guayas', serie,
      probabilidades: [{ horizonte: 2, probabilidad: 0.7 }, { horizonte: 3, probabilidad: 0.6 }, { horizonte: 4, probabilidad: null }] }, 3, 2)
    expect(c.pasado).toEqual([0.2, 0.3])
    expect(c.futuro).toEqual([{ horizonte: 2, probabilidad: 0.7 }, { horizonte: 3, probabilidad: 0.6 }])
  })
})
