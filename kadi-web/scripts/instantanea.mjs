// Guarda una copia de lo que la landing pide a la API, para mostrarla si la API no responde.
// Uso (con la API levantada): node scripts/instantanea.mjs [http://localhost:8081]
import { writeFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

const base = process.argv[2] ?? process.env.KADI_API ?? 'http://localhost:8081'

async function pedir(ruta) {
  const r = await fetch(base + ruta)
  if (!r.ok) throw new Error(`${ruta} respondió ${r.status}`)
  return r.json()
}

const [dengue, leptospirosis, provincias, estado, metricas] = await Promise.all([
  pedir('/api/riesgo?enfermedad=dengue'),
  pedir('/api/riesgo?enfermedad=leptospirosis'),
  pedir('/api/provincias'),
  pedir('/api/estado'),
  pedir('/api/metricas'),
])

const salida = fileURLToPath(new URL('../src/datos/respaldo.json', import.meta.url))
writeFileSync(salida, JSON.stringify({ riesgo: { dengue, leptospirosis }, provincias, estado, metricas }) + '\n')
console.log(`respaldo.json: ${dengue.length} + ${leptospirosis.length} riesgos, ${provincias.features.length} provincias, ` +
  `${metricas.length} métricas, datos hasta ${estado.ultima_semana_datos.fin}`)
