import { describe, expect, it } from 'vitest'
import { numero, porcentaje } from './formato'

describe('formato en español', () => {
  it('separa los miles con espacio y usa coma decimal', () => {
    expect(numero(17352)).toBe('17 352')
    expect(numero(667)).toBe('667')
    expect(numero(0.8721, 2)).toBe('0,87')
  })

  it('escribe porcentajes como la API', () => {
    expect(porcentaje(0.8703)).toBe('87 %')
    expect(porcentaje(0.1992)).toBe('19,9 %')
    expect(porcentaje(1)).toBe('100 %')
  })
})
