export type Direccion = 'abajo' | 'arriba'

/** Hacia dónde se movió el scroll, o null si el cambio es menor que el umbral (evita temblores). */
export function direccionScroll(anterior: number, actual: number, umbral = 8): Direccion | null {
  const delta = actual - anterior
  if (Math.abs(delta) < umbral) return null
  return delta > 0 ? 'abajo' : 'arriba'
}
