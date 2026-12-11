import { describe, expect, it } from 'vitest'
import { direccionScroll } from './direccionScroll'

describe('dirección del scroll', () => {
  it('ignora movimientos menores que el umbral', () => {
    expect(direccionScroll(100, 104)).toBe(null)
    expect(direccionScroll(100, 96)).toBe(null)
  })

  it('detecta si se baja o se sube', () => {
    expect(direccionScroll(100, 140)).toBe('abajo')
    expect(direccionScroll(400, 300)).toBe('arriba')
    expect(direccionScroll(0, 20)).toBe('abajo')
  })

  it('acepta otro umbral', () => {
    expect(direccionScroll(100, 104, 2)).toBe('abajo')
  })
})
