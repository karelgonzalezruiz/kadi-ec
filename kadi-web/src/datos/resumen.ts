import { diaYMes, rangoSemana, semanaPronostico } from './semanas'
import type { DetalleProvincia, Enfermedad, PesoVariable, RiesgoProvincia } from './tipos'

export interface ResumenSemana {
  altos: RiesgoProvincia[]
  medios: RiesgoProvincia[]
  top: (n: number) => RiesgoProvincia[]
  /** Semana pronosticada: "del 20 al 26 de diciembre de 2026" */
  rango: string
  /** "6 provincias en riesgo alto" / "1 provincia…" / "ninguna provincia en riesgo alto" */
  frase: string
}

/** La última semana con datos entre las dos enfermedades: la del boletín (como ServicioBoletin en la API). */
export function ultimaSemana(riesgo: Record<Enfermedad, RiesgoProvincia[]>): { anio: number; semana: number } | null {
  return [riesgo.dengue[0], riesgo.leptospirosis[0]].filter(r => r !== undefined)
    .reduce<RiesgoProvincia | null>((m, r) => m && m.anio * 100 + m.semana >= r.anio * 100 + r.semana ? m : r, null)
}

/** «Leptospirosis: datos hasta el 28 de noviembre» si su gaceta va atrás de la otra (como BoletinPdf.avisoAtraso en la API). */
export function avisoAtraso(riesgo: Record<Enfermedad, RiesgoProvincia[]>): string | undefined {
  const ultima = ultimaSemana(riesgo)
  for (const [enfermedad, [r]] of Object.entries(riesgo)) {
    if (r && ultima && r.anio * 100 + r.semana < ultima.anio * 100 + ultima.semana) {
      return `${enfermedad[0].toUpperCase()}${enfermedad.slice(1)}: datos hasta el ${diaYMes(semanaPronostico(r.anio, r.semana, 0).fin)}`
    }
  }
}

export function resumenSemana(riesgos: RiesgoProvincia[]): ResumenSemana {
  const ordenadas = [...riesgos].sort((a, b) => a.ranking - b.ranking)
  const altos = ordenadas.filter(r => r.nivel === 'alto')
  const medios = ordenadas.filter(r => r.nivel === 'medio')
  const primera = ordenadas[0]
  const rango = primera ? rangoSemana(semanaPronostico(primera.anio, primera.semana, primera.horizonte).inicio) : ''
  const frase = altos.length === 0 ? 'ninguna provincia en riesgo alto'
    : `${altos.length} ${altos.length === 1 ? 'provincia' : 'provincias'} en riesgo alto`
  return { altos, medios, top: n => ordenadas.slice(0, n), rango, frase }
}

const TEMAS: [nombre: string, variables: RegExp][] = [
  ['Época y población', /(_semana|^densidad.*)$/],
  ['Brotes recientes', /^(brote|semanas_desde_brote)/],
  ['Provincias vecinas', /^vecinos/],
  ['Casos recientes', /^(casos|log_casos|tasa|razon|tendencia)/],
  ['Lluvia y clima', /^(lluvia|agua|temp_|humedad)/],
]

/** Cuánto pesa cada tema en el pronóstico, de mayor a menor: suma las variables del modelo con los temas de Razones (API). */
export function temasDelModelo(pesos: PesoVariable[]): { nombre: string; peso: number }[] {
  return TEMAS.map(([nombre, variables]) => ({ nombre, peso: pesos.reduce((s, p) => s + (variables.test(p.variable) ? p.peso : 0), 0) }))
    .sort((a, b) => b.peso - a.peso)
}

/** Casos de cada año epidemiológico: la semana cuenta en el año de su miércoles, como en las gacetas. */
export function casosPorAnio(serie: DetalleProvincia['serie']): { anio: number; casos: number }[] {
  const anios = new Map<number, number>()
  for (const p of serie) {
    const dia = new Date(p.inicio + 'T00:00:00Z')
    dia.setUTCDate(dia.getUTCDate() + 3)
    anios.set(dia.getUTCFullYear(), (anios.get(dia.getUTCFullYear()) ?? 0) + p.casos)
  }
  return [...anios].map(([anio, casos]) => ({ anio, casos: Math.round(casos) }))
}

/**
 * La curva del pronóstico, con cada probabilidad en la semana de la que habla: `pasado` es lo que KADI había dicho con
 * `horizonte` semanas de anticipación para cada una de las últimas semanas, hasta la última con datos; `futuro`, lo que
 * dice hoy a 2, 3 y 4 semanas.
 */
export function curvaPronostico({ serie, probabilidades }: DetalleProvincia, horizonte: number, semanas = 20) {
  const dichas = serie.map(p => p.probabilidad).filter(p => p !== null)
  return {
    pasado: dichas.slice(0, dichas.length - horizonte).slice(-semanas),
    futuro: probabilidades.flatMap(p => p.probabilidad === null ? [] : [{ horizonte: p.horizonte, probabilidad: p.probabilidad }]),
  }
}
