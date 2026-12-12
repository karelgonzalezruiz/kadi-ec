// Las seis secciones del dashboard, en el orden del riel.

export type IdSeccion = 'panorama' | 'provincia' | 'escenarios' | 'tendencias' | 'modelo' | 'alertas'

export interface Seccion {
  id: IdSeccion
  nombre: string
  descripcion: string
  /** Trazo del icono, en una caja de 16 × 16 */
  icono: string
  /** Preguntas que el chat sugiere en esta sección ({provincia} se reemplaza por la seleccionada) */
  preguntas: string[]
}

export const SECCIONES: Seccion[] = [
  {
    id: 'panorama',
    nombre: 'Panorama',
    descripcion: 'El riesgo de brote en las 24 provincias y dónde conviene actuar primero.',
    icono: 'M2.5 2.5h4.5v4.5H2.5zM9 2.5h4.5v4.5H9zM2.5 9h4.5v4.5H2.5zM9 9h4.5v4.5H9z',
    preguntas: ['¿Qué provincias tienen riesgo alto?', '¿Dónde conviene intervenir primero?', '¿Cómo está la leptospirosis esta semana?'],
  },
  {
    id: 'provincia',
    nombre: 'Provincia',
    descripcion: 'El pronóstico de una provincia, sus casos, su lluvia y lo que vio cada fuente.',
    icono: 'M8 14s5-4.2 5-8A5 5 0 0 0 3 6c0 3.8 5 8 5 8zM8 7.5a1.5 1.5 0 1 0 0-3 1.5 1.5 0 0 0 0 3z',
    preguntas: ['¿Por qué {provincia} tiene ese riesgo?', '¿Cómo han ido los casos en {provincia}?', '¿Llovió más de lo normal en {provincia}?'],
  },
  {
    id: 'escenarios',
    nombre: 'Escenarios',
    descripcion: 'Qué mueve el riesgo y qué pasaría con otra lluvia, otra temperatura u otra humedad.',
    icono: 'M2 4.5h7.5m3 0H14M2 11.5h2m3 0h7M11 2.5v4M5.5 9.5v4',
    preguntas: ['¿Qué pasaría si llueve el doble en {provincia}?', '¿Qué variable pesa más en el riesgo de {provincia}?'],
  },
  {
    id: 'tendencias',
    nombre: 'Tendencias',
    descripcion: 'Casos semanales del país desde 2020, la época del año y las dos enfermedades juntas.',
    icono: 'M2 12.5l4-4.5 3 3 5-6M10.5 5H14v3.5',
    preguntas: ['¿Cómo va este año frente al anterior?', '¿En qué época del año hay más dengue?'],
  },
  {
    id: 'modelo',
    nombre: 'Modelo',
    descripcion: 'Qué tan bien anticipa KADI los brotes, medido en 2025 y 2026, años que el modelo no vio.',
    icono: 'M8 14A6 6 0 1 0 8 2a6 6 0 0 0 0 12zM8 10.5a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5z',
    preguntas: ['¿Qué tan confiable es el pronóstico?', '¿Qué modelo ganó y por qué?'],
  },
  {
    id: 'alertas',
    nombre: 'Alertas',
    descripcion: 'Las alertas que llegan en vivo desde Kafka y Spark, su historial y los mensajes rechazados.',
    icono: 'M8 2.5a4 4 0 0 0-4 4V10l-1.5 2h11L12 10V6.5a4 4 0 0 0-4-4zM6.5 13.5a1.5 1.5 0 0 0 3 0',
    preguntas: ['¿Cuáles fueron las últimas alertas?', '¿Qué provincias subieron a riesgo alto?'],
  },
]

export const seccionPorId = (id: string | undefined) => SECCIONES.find(s => s.id === id) ?? SECCIONES[0]
