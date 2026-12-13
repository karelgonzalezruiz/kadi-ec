import type Lenis from 'lenis'

// Desplazamiento suave compartido: la landing registra su instancia de Lenis; sin ella se usa el del navegador.
let lenis: Lenis | null = null

export function registrarLenis(instancia: Lenis | null) {
  lenis = instancia
}

/** Deja quieta la página (hay una ventana abierta) y devuelve la función que la suelta. El espacio de la barra de
 *  desplazamiento se conserva para que nada se corra. */
export function detenerScroll(): () => void {
  const { style } = document.documentElement
  style.scrollbarGutter = 'stable'
  style.overflow = 'hidden'
  lenis?.stop()
  return () => {
    style.overflow = ''
    style.scrollbarGutter = ''
    lenis?.start()
  }
}

/** El elemento con ese id o, si está oculto (anclas de fases en pantallas medianas), el primer ancestro visible con id. */
function visibleCon(id: string): HTMLElement | null {
  let el = document.getElementById(id)
  while (el && el.getClientRects().length === 0) el = el.parentElement?.closest<HTMLElement>('[id]') ?? null
  return el
}

/** Lleva la vista a la sección con ese id, dejando aire para la barra, y le pasa el foco del teclado. */
export function irA(id: string) {
  const destino = id === 'inicio' ? document.getElementById('inicio') : visibleCon(id)
  if (destino === null) return
  if (lenis) lenis.scrollTo(id === 'inicio' ? 0 : destino, { offset: -16, duration: 1.2 })
  else if (id === 'inicio') window.scrollTo({ top: 0 })
  else destino.scrollIntoView({ block: 'start' })
  // Así el siguiente Tab sigue desde la sección y no desde arriba de la página.
  if (!destino.hasAttribute('tabindex')) destino.tabIndex = -1
  destino.focus({ preventScroll: true })
}
