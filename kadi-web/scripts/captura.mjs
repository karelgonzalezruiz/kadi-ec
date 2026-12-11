// Captura de pantalla con Edge sin interfaz, para revisar la landing.
// Uso: node scripts/captura.mjs <ruta sin barra inicial, p. ej. dashboard o ""> <ancho> <alto> <salida.png> [escala] [--reducido]
// La ruta acepta ?y=1500 para bajar hasta esa altura antes de capturar.
import { execFileSync } from 'node:child_process'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'

const [ruta = '', ancho = '1920', alto = '1080', salida = 'captura.png', escala = '1', ...resto] = process.argv.slice(2)
const edge = 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe'
const base = process.env.KADI_WEB ?? 'http://localhost:5173'
const args = [
  '--headless=new', '--disable-gpu', '--hide-scrollbars', '--no-first-run', '--no-default-browser-check',
  `--user-data-dir=${join(tmpdir(), 'kadi-captura-edge')}`,
  `--force-device-scale-factor=${escala}`, `--window-size=${ancho},${alto}`,
  '--virtual-time-budget=6000', `--screenshot=${resolve(salida)}`,
]
if (resto.includes('--reducido')) args.push('--force-prefers-reduced-motion')
args.push(`${base}/${ruta.replace(/^\/+/, '')}`)
execFileSync(edge, args, { stdio: 'inherit' })
