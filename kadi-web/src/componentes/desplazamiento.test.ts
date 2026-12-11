import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { irA } from './desplazamiento'

const visible = (el: HTMLElement, si: boolean) => {
  el.getClientRects = () => (si ? [{}] : []) as unknown as DOMRectList
}

describe('irA', () => {
  beforeEach(() => { Element.prototype.scrollIntoView = vi.fn() })
  afterEach(() => { document.body.innerHTML = '' })

  it('mueve el foco del teclado a la sección de destino', () => {
    document.body.innerHTML = '<a id="enlace" href="#resultados">x</a><section id="resultados"></section>'
    const destino = document.getElementById('resultados')!
    visible(destino, true)
    document.getElementById('enlace')!.focus()
    irA('resultados')
    expect(document.activeElement).toBe(destino)
    expect(destino.tabIndex).toBe(-1)
  })

  it('si el ancla está oculta (fases en tableta), va a la sección que la contiene', () => {
    document.body.innerHTML = '<section id="fases"><span id="fase-02"></span></section>'
    const seccion = document.getElementById('fases')!
    visible(seccion, true)
    visible(document.getElementById('fase-02')!, false)
    irA('fase-02')
    expect(seccion.scrollIntoView).toHaveBeenCalled()
    expect(document.activeElement).toBe(seccion)
  })
})
