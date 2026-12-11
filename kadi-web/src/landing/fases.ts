// Las cinco fases del sistema, en el orden en que viaja el dato.

export interface Fase {
  numero: string
  nombre: string
  /** Una línea para el menú de la barra */
  linea: string
  /** Dos frases para la sección de fases */
  texto: string
  tecnologias: string[]
}

export const FASES: Fase[] = [
  {
    numero: '01',
    nombre: 'Ingesta',
    linea: 'Lee las gacetas del MSP y baja lluvia, clima, radar y población.',
    texto: 'Cada semana se leen las gacetas epidemiológicas del Ministerio de Salud y se descargan la lluvia satelital, ' +
      'el clima, el agua estancada vista por radar y la población de cada provincia. Todo llega crudo a /raw en HDFS.',
    tecnologias: ['Python', 'pdfplumber', 'Earth Engine'],
  },
  {
    numero: '02',
    nombre: 'Batch',
    linea: 'Limpia, une y calcula las variables de cada provincia y semana.',
    texto: 'Spark limpia y une las cinco fuentes en una tabla de provincia por semana desde 2020, y calcula el canal ' +
      'endémico, los rezagos y la lluvia acumulada. El resultado se guarda en Parquet, listo para entrenar.',
    tecnologias: ['Spark', 'HDFS', 'Parquet'],
  },
  {
    numero: '03',
    nombre: 'Modelo',
    linea: 'Compara cuatro modelos y elige el que menos brotes deja escapar.',
    texto: 'Se entrenan regresión logística, random forest, gradient boosting y un ensamble para pronosticar a 2, 3 y 4 ' +
      'semanas. Gana el que detecta más brotes reales en datos que nunca vio, y queda registrado en MLflow.',
    tecnologias: ['Spark MLlib', 'MLflow'],
  },
  {
    numero: '04',
    nombre: 'Streaming',
    linea: 'Recibe cada semana nueva y emite alertas en segundos.',
    texto: 'Cuando llega una semana nueva, Kafka la entrega a Spark Structured Streaming, que la puntúa con el modelo ' +
      'ganador y publica una alerta por cada provincia que cruza el umbral.',
    tecnologias: ['Kafka', 'Structured Streaming'],
  },
  {
    numero: '05',
    nombre: 'Servicio',
    linea: 'Sirve el riesgo, las explicaciones y el chat al dashboard.',
    texto: 'Una API reactiva entrega el riesgo, las series y las alertas en vivo desde PostgreSQL con PostGIS. Un modelo ' +
      'de lenguaje local explica cada pronóstico y responde preguntas sin que los datos salgan del equipo.',
    tecnologias: ['PostgreSQL', 'PostGIS', 'Spring WebFlux', 'Ollama'],
  },
]
