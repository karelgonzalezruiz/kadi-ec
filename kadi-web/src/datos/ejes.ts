const FACTORES = [1, 1.5, 2, 2.5, 3, 4, 5, 6, 8, 10]

/** El paso «redondo» más chico que no baja de `bruto`: 1, 1.5, 2, 2.5, 3, 4, 5, 6 u 8 por una potencia de 10. */
export function pasoRedondo(bruto: number): number {
  if (!(bruto > 0)) return 1
  const potencia = 10 ** Math.floor(Math.log10(bruto))
  return (FACTORES.find(f => f * potencia >= bruto * (1 - 1e-9)) ?? 10) * potencia
}

/**
 * Marcas de 0 a `max` en `divisiones` tramos iguales con paso redondo. Sirve para un segundo eje: con las mismas
 * divisiones que el primero, cada rótulo cae sobre una línea de la rejilla y ninguno queda fuera del gráfico.
 */
export function marcasAlineadas(max: number, divisiones: number): number[] {
  const tramos = Math.max(1, Math.round(divisiones))
  const paso = pasoRedondo(Math.max(max, 1e-9) / tramos)
  return Array.from({ length: tramos + 1 }, (_, i) => Math.round(i * paso * 1e6) / 1e6)
}
