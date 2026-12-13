// Respuestas de la API de KADI (snake_case, igual que el JSON).

export type Enfermedad = 'dengue' | 'leptospirosis'
export type Nivel = 'alto' | 'medio' | 'bajo'

export interface RiesgoProvincia {
  cod_provincia: string
  provincia: string
  region: string
  anio: number
  semana: number
  horizonte: number
  probabilidad: number
  nivel: Nivel
  ranking: number
  brote_real: boolean | null
  casos: number
  tasa100k: number
  umbral: number
  lluvia_mm: number | null
  agua_estancada_pct: number | null
}

export interface Semana {
  anio: number
  semana: number
  idx: number
  inicio: string
  fin: string
}

export interface Estado {
  ultima_semana_datos: Semana
  ultima_semana_prediccion: Semana
  provincias: number
  alertas_registradas: number
  ultima_alerta: string | null
}

/** Una semana de la serie de una provincia (/api/series). */
export interface PuntoSerie {
  anio: number
  semana: number
  inicio: string
  casos: number
  umbral: number
  lluvia_mm: number | null
  agua_estancada_pct: number | null
  probabilidad: number | null
  nivel: Nivel | null
  estimada: boolean
}

/** La provincia con más riesgo de dengue, la que la landing usa de ejemplo. */
export interface DetalleProvincia {
  cod_provincia: string
  provincia: string
  /** Todas las semanas desde 2020 */
  serie: Pick<PuntoSerie, 'inicio' | 'casos' | 'umbral' | 'probabilidad'>[]
  probabilidades: { horizonte: number; probabilidad: number | null }[]
}

export interface Metrica {
  enfermedad: Enfermedad
  horizonte: number
  modelo: string
  conjunto: 'prueba' | 'validacion'
  ganador: boolean
  umbral: number
  recall: number
  precision: number
  f1: number
  f2: number
  auc_roc: number
  auc_pr: number
  episodios: number
  detectados: number
  anticipacion_semanas: number | null
}

export interface PropiedadesProvincia {
  cod_provincia: string
  provincia: string
  region: string
  poblacion: number
  area_km2: number
  densidad_hab_km2: number
  lat: number
  lon: number
}

export type Anillo = [number, number][]

export interface ProvinciasGeo {
  type: 'FeatureCollection'
  features: {
    type: 'Feature'
    properties: PropiedadesProvincia
    geometry: { type: 'MultiPolygon'; coordinates: Anillo[][] } | { type: 'Polygon'; coordinates: Anillo[] }
  }[]
}

/** Parte del pronóstico que depende de una variable del modelo; todas suman 1 (/api/modelos/pesos). */
export interface PesoVariable { variable: string; peso: number }

export interface DatosLanding {
  riesgo: Record<Enfermedad, RiesgoProvincia[]>
  provincias: ProvinciasGeo
  estado: Estado
  metricas: Metrica[]
  pesos: PesoVariable[]
  detalle: DetalleProvincia
  /** true si la API no respondió y se muestra la copia guardada */
  respaldo: boolean
  /** "5 de diciembre de 2026": fin de la última semana con datos */
  fechaDatos: string
}
