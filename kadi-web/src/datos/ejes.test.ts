import { describe, expect, it } from 'vitest'
import { marcasAlineadas, pasoRedondo } from './ejes'

describe('marcas de un segundo eje', () => {
  it('elige pasos redondos', () => {
    expect(pasoRedondo(72.5)).toBe(80)
    expect(pasoRedondo(25.3)).toBe(30)
    expect(pasoRedondo(50)).toBe(50)
    expect(pasoRedondo(0.7)).toBe(0.8)
  })

  it('reparte el eje en los mismos tramos que el otro y cubre el máximo', () => {
    const m = marcasAlineadas(290, 4)
    expect(m).toEqual([0, 80, 160, 240, 320])
    expect(m.at(-1)).toBeGreaterThanOrEqual(290)
    expect(marcasAlineadas(100, 4)).toEqual([0, 25, 50, 75, 100])
  })

  it('no falla sin lluvia', () => {
    expect(marcasAlineadas(0, 3)).toHaveLength(4)
  })
})
