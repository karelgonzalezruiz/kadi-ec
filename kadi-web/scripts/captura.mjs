// Captura de pantalla con Edge (vía puppeteer-core), para revisar la landing.
// Uso: node scripts/captura.mjs <ruta> <ancho> <alto> <salida.png> [opciones]
//   ruta sin barra inicial: "" (inicio) o "dashboard"
//   --escala=2     densidad de píxeles (2 = pantalla retina/4K)
//   --y=1500       baja hasta esa altura antes de capturar
//   --id=fases     baja hasta la sección con ese id
//   --completa     captura la página entera
//   --reducido     simula prefers-reduced-motion
//   --espera=1500  milisegundos extra antes de capturar
//   --hover=css    pasa el mouse sobre ese elemento
//   --sin-api      bloquea /api para ver la landing con el respaldo
import puppeteer from 'puppeteer-core'
import { resolve } from 'node:path'

const [ruta = '', ancho = '1920', alto = '1080', salida = 'captura.png', ...resto] = process.argv.slice(2)
const opcion = nombre => resto.find(o => o.startsWith(`--${nombre}`))?.split('=')[1] ?? (resto.includes(`--${nombre}`) ? true : undefined)
const base = process.env.KADI_WEB ?? 'http://localhost:5173'

const navegador = await puppeteer.launch({
  executablePath: 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  headless: true,
  args: ['--hide-scrollbars', '--no-first-run', '--no-default-browser-check'],
})
try {
  const pagina = await navegador.newPage()
  pagina.on('pageerror', e => console.error('error en la página:', e.message))
  await pagina.setViewport({ width: Number(ancho), height: Number(alto), deviceScaleFactor: Number(opcion('escala') ?? 1) })
  if (opcion('sin-api')) {
    await pagina.setRequestInterception(true)
    pagina.on('request', r => new URL(r.url()).pathname.startsWith('/api/') ? r.abort() : r.continue())
  }
  if (opcion('reducido')) await pagina.emulateMediaFeatures([{ name: 'prefers-reduced-motion', value: 'reduce' }])
  await pagina.goto(`${base}/${ruta.replace(/^\/+/, '')}`, { waitUntil: 'networkidle0' })
  await pagina.evaluate(() => document.fonts.ready)
  const espera = ms => new Promise(r => setTimeout(r, ms))
  await espera(400)
  if (opcion('completa')) {
    // Recorre la página para que se disparen las animaciones de entrada; luego vuelve arriba.
    await pagina.evaluate(async () => {
      for (let p = 0; p < document.documentElement.scrollHeight; p += 300) {
        window.scrollTo(0, p); await new Promise(r => setTimeout(r, 60))
      }
      window.scrollTo(0, 0)
    })
    await espera(1200)
  }
  const id = opcion('id')
  const y = opcion('y')
  if (id) await pagina.evaluate(i => document.getElementById(i)?.scrollIntoView({ block: 'start' }), id)
  else if (y) {
    // Baja por pasos para que la página vea el desplazamiento como lo haría una persona.
    await pagina.evaluate(async destino => {
      for (let p = 0; p <= destino; p += 120) { window.scrollTo(0, p); await new Promise(r => setTimeout(r, 16)) }
      window.scrollTo(0, destino)
    }, Number(y))
  }
  const hover = opcion('hover')
  if (hover) await pagina.hover(hover)
  await espera(Number(opcion('espera') ?? 1500))
  await pagina.screenshot({ path: resolve(salida), fullPage: Boolean(opcion('completa')) })
  console.log('captura:', resolve(salida))
} finally {
  await navegador.close()
}
