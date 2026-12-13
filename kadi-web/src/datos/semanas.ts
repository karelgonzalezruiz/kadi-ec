// Semanas epidemiológicas con el mismo criterio que la API (Semana.inicioDe y TextoExplicacion.rango):
// la semana va de domingo a sábado y la semana 1 es la que contiene el 4 de enero. Fechas en UTC.

const DIA_MS = 86_400_000

const MESES = ['enero', 'febrero', 'marzo', 'abril', 'mayo', 'junio', 'julio', 'agosto', 'septiembre',
  'octubre', 'noviembre', 'diciembre']

/** Domingo en que empieza la semana epidemiológica. */
export function inicioSemana(anio: number, semana: number): Date {
  const cuatroDeEnero = Date.UTC(anio, 0, 4)
  const domingo = cuatroDeEnero - new Date(cuatroDeEnero).getUTCDay() * DIA_MS
  return new Date(domingo + (semana - 1) * 7 * DIA_MS)
}

/** Semana sobre la que habla un pronóstico hecho con datos de (anio, semana) a `horizonte` semanas. */
export function semanaPronostico(anio: number, semana: number, horizonte: number): { inicio: Date; fin: Date } {
  const inicio = new Date(inicioSemana(anio, semana).getTime() + horizonte * 7 * DIA_MS)
  return { inicio, fin: new Date(inicio.getTime() + 6 * DIA_MS) }
}

/** "28 de noviembre". */
export function diaYMes(d: Date): string {
  return `${d.getUTCDate()} de ${MESES[d.getUTCMonth()]}`
}

/** "28 de noviembre de 2026". */
export function fecha(d: Date): string {
  return `${diaYMes(d)} de ${d.getUTCFullYear()}`
}

/** "del 20 al 26 de diciembre de 2026" o "del 27 de diciembre de 2026 al 2 de enero de 2027". */
export function rangoSemana(inicio: Date): string {
  const fin = new Date(inicio.getTime() + 6 * DIA_MS)
  if (inicio.getUTCMonth() === fin.getUTCMonth()) {
    return `del ${inicio.getUTCDate()} al ${fecha(fin)}`
  }
  const anio = inicio.getUTCFullYear() === fin.getUTCFullYear() ? '' : ` de ${inicio.getUTCFullYear()}`
  return `del ${inicio.getUTCDate()} de ${MESES[inicio.getUTCMonth()]}${anio} al ${fecha(fin)}`
}
