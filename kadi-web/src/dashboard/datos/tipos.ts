// Respuestas de la API que usa el dashboard (además de las de ../../datos/tipos).
import type { Enfermedad, Nivel } from '../../datos/tipos'

export type { Enfermedad, Nivel, RiesgoProvincia, Semana, Estado, ProvinciasGeo, PropiedadesProvincia, Metrica } from '../../datos/tipos'

/** Alerta que publica el streaming en alertas-riesgo (WebSocket y /api/alertas). */
export interface Alerta {
  provincia: string
  cod_prov: string
  anio: number
  semana_epi: number
  enfermedad: Enfermedad
  horizonte_semanas: number
  probabilidad: number
  nivel: Nivel
  ranking: number
  factores: string[]
  casos_semana: number | null
  modelo: string
  umbral: number | null
  generado: string
  recibida: string | null
}

/** Una semana de /api/series (por provincia o nacional). */
export interface PuntoSerieCompleto {
  anio: number
  semana: number
  inicio: string
  casos: number
  umbral: number
  brote: number | null
  provincias_en_brote: number | null
  lluvia_mm: number | null
  lluvia_anomalia: number | null
  temp_media_c: number | null
  humedad_media_pct: number | null
  agua_estancada_pct: number | null
  estimada: boolean
  probabilidad: number | null
  nivel: Nivel | null
}

export interface Aporte {
  variable: string
  descripcion: string
  valor: number
  promedio: number
  aporte: number
}

export interface Explicacion {
  enfermedad: Enfermedad
  horizonte: number
  cod_provincia: string
  provincia: string
  anio: number
  semana: number
  probabilidad: number
  nivel: Nivel
  umbral: number
  aportes: Aporte[]
}

export interface ResumenAnual {
  enfermedad: Enfermedad
  anio: number
  semanas: number
  casos: number
  semanas_con_brote: number
  max_provincias_en_brote: number
  lluvia_media_mm: number | null
}

export interface RespuestaChat {
  respuesta: string
  herramientas: string[]
  verificada: boolean
  modelo: string
}
