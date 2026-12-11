import { cleanup, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import type { RiesgoProvincia } from '../datos/tipos'
import { Telegram } from './QueHace'

const fila = (nivel: RiesgoProvincia['nivel'], probabilidad: number) =>
  ({ provincia: 'Guayas', nivel, probabilidad }) as RiesgoProvincia

describe('tarjeta de Telegram', () => {
  afterEach(cleanup)

  it('dice el nivel real de la provincia, no siempre «alto»', () => {
    render(<Telegram top={fila('medio', 0.12)} />)
    expect(screen.getByText(/Riesgo/).textContent).toContain('Riesgo medio de dengue en Guayas')
  })

  it('en riesgo alto dice «alto»', () => {
    render(<Telegram top={fila('alto', 0.87)} />)
    expect(screen.getByText(/Riesgo/).textContent).toContain('Riesgo alto de dengue en Guayas')
  })
})
