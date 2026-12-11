// Números en español: espacio (no separable) para los miles y coma decimal, como el informe y la API.

const ESPACIO = ' '

/** 17352 → "17 352"; 0.8721 con 2 decimales → "0,87". */
export function numero(n: number, decimales = 0): string {
  const [entero, fraccion] = Math.abs(n).toFixed(decimales).split('.')
  const miles = entero.replace(/\B(?=(\d{3})+(?!\d))/g, ESPACIO)
  return (n < 0 ? '−' : '') + miles + (fraccion ? ',' + fraccion : '')
}

/** Probabilidad 0–1 como porcentaje: entero si está a menos de 0,05 de uno (o es ≥ 100), si no con un decimal. */
export function porcentaje(p: number): string {
  const x = p * 100
  const entero = Math.abs(x - Math.round(x)) < 0.05 || Math.abs(x) >= 100
  return numero(x, entero ? 0 : 1) + ESPACIO + '%'
}
