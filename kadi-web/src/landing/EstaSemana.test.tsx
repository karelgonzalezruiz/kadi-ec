import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import respaldo from '../datos/respaldo.json'
import type { DatosLanding } from '../datos/tipos'
import { EstaSemana } from './EstaSemana'

vi.mock('../datos/api', () => ({ useDatosLanding: () => respaldo as unknown as DatosLanding }))
// jsdom no mide ni observa: el mapa no se dibuja, pero la lista y las pestañas sí.
class SinObservar { observe() {} unobserve() {} disconnect() {} takeRecords() { return [] } }
vi.stubGlobal('ResizeObserver', SinObservar)
vi.stubGlobal('IntersectionObserver', SinObservar)

const activa = () => screen.getByRole('tab', { selected: true }).textContent
const fila = (lista: number, i: number) => within(screen.getAllByRole('list')
  .filter(l => l.tagName === 'OL')[lista]).getAllByRole('button')[i]

describe('lista de provincias de «Esta semana»', () => {
  afterEach(cleanup)

  it('un clic en una provincia cambia el mapa a su enfermedad y la elige, en los dos sentidos', () => {
    render(<MemoryRouter><EstaSemana /></MemoryRouter>)
    expect(activa()).toBe('Dengue')
    fireEvent.click(fila(1, 1))
    expect(activa()).toBe('Leptospirosis')
    expect(fila(1, 1).getAttribute('aria-pressed')).toBe('true')
    fireEvent.click(fila(0, 2))
    expect(activa()).toBe('Dengue')
    expect(fila(0, 2).getAttribute('aria-pressed')).toBe('true')
    expect(fila(1, 1).getAttribute('aria-pressed')).toBe('false')
  })

  it('otro clic en la misma provincia la suelta', () => {
    render(<MemoryRouter><EstaSemana /></MemoryRouter>)
    fireEvent.click(fila(0, 0))
    fireEvent.click(fila(0, 0))
    expect(fila(0, 0).getAttribute('aria-pressed')).toBe('false')
    expect(activa()).toBe('Dengue')
  })
})
