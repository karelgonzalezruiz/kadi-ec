import { describe, expect, it } from 'vitest'
import { inicioSemana, rangoSemana, semanaPronostico } from './semanas'

const dia = (d: Date) => d.toISOString().slice(0, 10)

describe('semanas epidemiológicas', () => {
  it('la semana empieza el domingo; la 1 contiene el 4 de enero', () => {
    expect(dia(inicioSemana(2026, 48))).toBe('2026-11-29')
    expect(dia(inicioSemana(2020, 1))).toBe('2019-12-29')
  })

  it('la semana pronosticada suma el horizonte', () => {
    const d = semanaPronostico(2026, 48, 3)
    expect(dia(d.inicio)).toBe('2026-12-20')
    expect(dia(d.fin)).toBe('2026-12-26')
  })

  it('escribe el rango como la API', () => {
    expect(rangoSemana(semanaPronostico(2026, 48, 3).inicio)).toBe('del 20 al 26 de diciembre de 2026')
    expect(rangoSemana(semanaPronostico(2026, 47, 4).inicio)).toBe('del 20 al 26 de diciembre de 2026')
    expect(rangoSemana(inicioSemana(2026, 48))).toBe('del 29 de noviembre al 5 de diciembre de 2026')
  })

  it('un rango que cruza de año nombra los dos años', () => {
    expect(rangoSemana(semanaPronostico(2026, 52, 0).inicio)).toBe('del 27 de diciembre de 2026 al 2 de enero de 2027')
  })
})
