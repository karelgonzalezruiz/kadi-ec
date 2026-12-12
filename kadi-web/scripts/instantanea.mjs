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

// Igual que deLaApi en src/datos/api.ts: la provincia con más riesgo de dengue, que la landing usa de ejemplo.
const top = dengue[0]
const serie = (await pedir(`/api/series?enfermedad=dengue&horizonte=${top.horizonte}&provincia=${top.cod_provincia}&desde=2020-01`))
  .map(({ inicio, casos, umbral }) => ({ inicio, casos, umbral }))
const probabilidades = []
for (const horizonte of [2, 3, 4]) {
  const lista = await pedir(`/api/riesgo?enfermedad=dengue&horizonte=${horizonte}`)
  probabilidades.push({ horizonte, probabilidad: lista.find(f => f.cod_provincia === top.cod_provincia)?.probabilidad ?? null })
}
const explicacion = await pedir(`/api/explicacion?enfermedad=dengue&horizonte=${top.horizonte}&provincia=${top.cod_provincia}`)
const aportes = explicacion.aportes.map(({ variable, aporte }) => ({ variable, aporte }))
const detalle = { cod_provincia: top.cod_provincia, provincia: top.provincia, serie, probabilidades, aportes }

const salida = fileURLToPath(new URL('../src/datos/respaldo.json', import.meta.url))
writeFileSync(salida, JSON.stringify({ riesgo: { dengue, leptospirosis }, provincias, estado, metricas, detalle }) + '\n')
console.log(`respaldo.json: ${dengue.length} + ${leptospirosis.length} riesgos, ${provincias.features.length} provincias, ` +
  `${metricas.length} métricas, datos hasta ${estado.ultima_semana_datos.fin}`)
