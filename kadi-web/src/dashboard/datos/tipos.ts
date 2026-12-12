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

/** Fila de /api/metricas (una por enfermedad, horizonte, modelo y conjunto). */
export interface MetricaModelo {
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
  vp: number
  fp: number
  fn: number
  vn: number
  tasa_alertas: number
  episodios: number
  detectados: number
  anticipacion_semanas: number | null
  configuracion: string | null
  precision_alto: number | null
}

export interface PuntoCurva { umbral: number; fpr: number; recall: number; precision: number }

export interface ConjuntoCurvas {
  conjunto: 'prueba' | 'validacion'
  desde: number
  hasta: number
  positivos: number
  negativos: number
  prevalencia: number
  auc_roc: number
  auc_pr: number
  operacion: PuntoCurva
  puntos: PuntoCurva[]
}

export interface Curvas { enfermedad: Enfermedad; horizonte: number; modelo: string; umbral: number; conjuntos: ConjuntoCurvas[] }

export interface Simulacion {
  observado: Explicacion
  simulado: Explicacion
  escenario: { factor_lluvia: number; agua_pct: number | null; delta_temperatura: number; delta_humedad: number }
  cambio_puntos: number
}

export interface TextoExplicacion { texto: string; fuente: 'ollama' | 'plantilla'; modelo: string | null; explicacion: Explicacion }

export interface ErrorIngesta { topico: string; mensaje: string; motivo: string; origen: string; detectado: string; recibido: string }
