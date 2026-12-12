import { describe, expect, it } from 'vitest'
import { casosPorMes, resumenSemana, temasDelRiesgo, ultimaSemana } from './resumen'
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

describe('por qué ese riesgo', () => {
  it('suma las variables por tema, ordena por lo que más empuja y deja fuera la densidad', () => {
    const temas = temasDelRiesgo([
      { variable: 'razon_umbral', aporte: 1.2 }, { variable: 'log_casos_lag1', aporte: 0.3 }, { variable: 'brote_lag1', aporte: -0.5 },
      { variable: 'humedad_media_pct', aporte: -0.02 }, { variable: 'lluvia_mm', aporte: 0.05 }, { variable: 'cos_semana', aporte: 0 },
      { variable: 'vecinos_tasa_lag1', aporte: 0.1 }, { variable: 'densidad_hab_km2', aporte: 9 },
    ])
    expect(temas.map(t => t.nombre)).toEqual(['Casos recientes', 'Brotes recientes', 'Provincias vecinas', 'Lluvia y clima', 'Época del año'])
    expect(temas[0].aporte).toBeCloseTo(1.5)
    expect(temas[1].aporte).toBe(-0.5)
    expect(temas[3].aporte).toBeCloseTo(0.03)
  })
})

describe('historial por mes', () => {
  it('promedia las semanas de cada mes y marca brote si lo hubo en la mitad o más', () => {
    const semana = (inicio: string, casos: number, umbral: number) => ({ inicio, casos, umbral })
    expect(casosPorMes([
      semana('2019-12-29', 10, 50), semana('2020-01-05', 30, 50),
      semana('2020-02-02', 60, 50), semana('2020-02-09', 20, 50), semana('2020-03-01', 1, 0),
    ])).toEqual([
      { mes: '2020-01', porSemana: 20, enBrote: false },
      { mes: '2020-02', porSemana: 40, enBrote: true },
      { mes: '2020-03', porSemana: 1, enBrote: false },
    ])
  })
})
