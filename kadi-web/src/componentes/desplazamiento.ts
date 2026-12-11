import type Lenis from 'lenis'

// Desplazamiento suave compartido: la landing registra su instancia de Lenis; sin ella se usa el del navegador.
let lenis: Lenis | null = null

export function registrarLenis(instancia: Lenis | null) {
  lenis = instancia
}

/** Lleva la vista a la sección con ese id, dejando aire para la barra. */
export function irA(id: string) {
  const destino = id === 'inicio' ? 0 : document.getElementById(id)
  if (destino === null) return
  if (lenis) {
    lenis.scrollTo(destino, { offset: -16, duration: 1.2 })
    return
  }
  if (destino === 0) window.scrollTo({ top: 0 })
  else destino.scrollIntoView({ block: 'start' })
}
