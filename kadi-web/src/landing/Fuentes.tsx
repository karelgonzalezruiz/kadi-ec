import { motion, useReducedMotion } from 'motion/react'
import { useEffect, useMemo, useRef, useState } from 'react'
import { IsotipoMetal } from '../componentes/marca/Logo'
import { Encabezado, Seccion } from '../componentes/Seccion'
import { useDatosLanding } from '../datos/api'
import { porcentaje } from '../datos/formato'
import { resumenSemana } from '../datos/resumen'
import { COLOR_NIVEL } from '../dashboard/graficos/util'

/** Qué es cada fuente y quién la produce. */
const FUENTES = [
  { sigla: 'MSP', nombre: 'Gacetas epidemiológicas', detalle: 'Casos semanales de dengue y leptospirosis por provincia', origen: 'Ministerio de Salud Pública' },
  { sigla: 'S-1', nombre: 'Sentinel-1', detalle: 'Radar que ve el agua estancada, aun con nubes', origen: 'Agencia Espacial Europea · Copernicus' },
  { sigla: 'CHIRPS', nombre: 'CHIRPS', detalle: 'Lluvia diaria estimada con satélites y estaciones', origen: 'Climate Hazards Center · UCSB' },
  { sigla: 'METEO', nombre: 'Open-Meteo', detalle: 'Temperatura y humedad de cada día', origen: 'Modelos meteorológicos abiertos' },
  { sigla: 'INEC', nombre: 'Proyecciones de población', detalle: 'Habitantes y densidad, para calcular tasas por 100 000', origen: 'Instituto Nacional de Estadística y Censos' },
]

// Todo el diagrama se dibuja en un lienzo de 1600 × 700 unidades que escala con el panel.
const ANCHO = 1600
const ALTO = 700
const FILAS = [110, 230, 350, 470, 590]
const INICIO = 500
const CENTRO = { x: 880, y: 350 }
/** El contenedor de la K: un cuadrado de LADO unidades con puertos de entrada a la izquierda y de salida a la derecha. */
const LADO = 250
const IZQ = CENTRO.x - LADO / 2 - 10
const DER = CENTRO.x + LADO / 2 + 10
const DESTINO = 1180
const PUERTOS = FILAS.map((_, i) => CENTRO.y + (i - 2) * 36)
const ENTRADAS = FILAS.map((y, i) => `M${INICIO},${y} C${INICIO + 160},${y} ${IZQ - 150},${PUERTOS[i]} ${IZQ},${PUERTOS[i]}`)
const SALIDAS = [-1, 0, 1].map(k => {
  const y = CENTRO.y + k * 36
  return `M${DER},${y} C${DER + 80},${y} ${DESTINO - 70},${CENTRO.y} ${DESTINO},${CENTRO.y}`
})

const pct = (v: number, total: number) => `${(v / total) * 100}%`

type Muestra = [number, number][]

/** Puntos a lo largo de un trazo SVG, para mover partículas sin volver a medir el trazo en cada cuadro. */
function muestrear(d: string, n = 220): Muestra {
  const trazo = document.createElementNS('http://www.w3.org/2000/svg', 'path')
  trazo.setAttribute('d', d)
  const largo = trazo.getTotalLength()
  return Array.from({ length: n + 1 }, (_, i) => {
    const p = trazo.getPointAtLength((largo * i) / n)
    return [p.x, p.y]
  })
}

/** Partículas que viajan por las curvas hacia el contenedor y salen hacia la tarjeta de prioridad. Se pausan fuera de pantalla. */
function Particulas({ activa }: { activa: number }) {
  const lienzo = useRef<HTMLCanvasElement>(null)
  const activaRef = useRef(activa)
  activaRef.current = activa

  useEffect(() => {
    const canvas = lienzo.current
    if (!canvas) return
    const ctx = canvas.getContext('2d')
    if (!ctx) return
    const entradas = ENTRADAS.map(d => muestrear(d))
    const salidas = SALIDAS.map(d => muestrear(d, 160))
    let cuadro = 0
    let visible = false

    const ajustar = () => {
      const r = canvas.getBoundingClientRect()
      const dpr = Math.min(window.devicePixelRatio || 1, 2)
      canvas.width = r.width * dpr
      canvas.height = r.height * dpr
      ctx.setTransform((r.width * dpr) / ANCHO, 0, 0, (r.height * dpr) / ALTO, 0, 0)
    }

    const punto = (m: Muestra, t: number, radio: number, alfa: number) => {
      const i = Math.floor(t * (m.length - 1))
      for (let k = 0; k < 10; k++) {
        const [x, y] = m[Math.max(0, i - k * 1.5 | 0)]
        ctx.beginPath()
        ctx.arc(x, y, radio * (1 - k * 0.07), 0, Math.PI * 2)
        ctx.fillStyle = `rgba(245,243,238,${alfa * (1 - k / 10) * (k === 0 ? 1 : 0.5)})`
        ctx.fill()
      }
    }

    const dibujar = (ms: number) => {
      ctx.clearRect(0, 0, ANCHO, ALTO)
      const s = ms / 1000
      entradas.forEach((m, i) => {
        const fuerte = i === activaRef.current
        for (let k = 0; k < 3; k++) {
          const t = (s / 3.4 + k / 3 + i * 0.13) % 1
          punto(m, t, fuerte ? 3.4 : 2.4, (fuerte ? 0.95 : 0.45) * Math.sin(Math.PI * t))
        }
      })
      salidas.forEach((m, i) => {
        for (let k = 0; k < 2; k++) {
          const t = (s / 2.4 + k / 2 + i * 0.21) % 1
          punto(m, t, i === 1 ? 3 : 2.4, (i === 1 ? 0.9 : 0.6) * Math.sin(Math.PI * t))
        }
      })
      if (visible) cuadro = requestAnimationFrame(dibujar)
    }

    const observador = new IntersectionObserver(([e]) => {
      visible = e.isIntersecting
      cancelAnimationFrame(cuadro)
      if (visible) cuadro = requestAnimationFrame(dibujar)
    })
    observador.observe(canvas)
    ajustar()
    window.addEventListener('resize', ajustar)
    return () => { observador.disconnect(); cancelAnimationFrame(cuadro); window.removeEventListener('resize', ajustar) }
  }, [])

  return <canvas ref={lienzo} aria-hidden className="pointer-events-none absolute inset-0 h-full w-full" />
}

/** La K dentro de su contenedor, como el ícono de Sypnase: superficie de metal oscuro y un haz de luz que recorre el borde. */
function Contenedor({ className = '' }: { className?: string }) {
  const reducido = useReducedMotion()
  return (
    <div className={`relative aspect-square overflow-hidden rounded-[26%] p-px shadow-[0_40px_90px_-30px_rgb(0_0_0),0_0_70px_-10px_rgb(255_255_255/0.08)] ${className}`}>
      <div aria-hidden className="absolute inset-0 bg-white/[0.12]" />
      <motion.div aria-hidden className="absolute -inset-1/2 bg-[conic-gradient(from_0deg,transparent_0deg,transparent_250deg,rgb(255_255_255/0.85)_330deg,transparent_360deg)]"
        animate={reducido ? undefined : { rotate: 360 }} transition={{ duration: 6, ease: 'linear', repeat: Infinity }} />
      <div className="relative grid size-full place-items-center rounded-[calc(26%-1px)] bg-[linear-gradient(180deg,#2c2c2c,#161616_60%,#101010)] shadow-[inset_0_1px_0_rgb(255_255_255/0.14),inset_0_-12px_30px_rgb(0_0_0/0.5)]">
        <div aria-hidden className="absolute inset-0 rounded-[inherit] bg-[radial-gradient(60%_50%_at_50%_0%,rgb(255_255_255/0.09),transparent)]" />
        <IsotipoMetal className="relative w-[54%] drop-shadow-[0_6px_14px_rgb(0_0_0/0.7)]" />
      </div>
    </div>
  )
}

/** Cinco fuentes entran, una prioridad sale: el diagrama de convergencia en el contenedor de la K. */
export function Fuentes() {
  const datos = useDatosLanding()
  const reducido = useReducedMotion()
  const [activa, setActiva] = useState(0)
  const resumen = useMemo(() => (datos ? resumenSemana(datos.riesgo.dengue) : null), [datos])

  useEffect(() => {
    if (reducido) return
    const t = setInterval(() => setActiva(a => (a + 1) % FUENTES.length), 2000)
    return () => clearInterval(t)
  }, [reducido])

  const prioridad = (
    <div className="rounded-2xl border border-white/10 bg-black/50 p-5 shadow-[inset_0_1px_0_rgb(255_255_255/0.08),0_30px_80px_-30px_rgb(0_0_0)] backdrop-blur-xl 2xl:p-7">
      <p className="text-[15px] font-medium text-texto 2xl:text-[18px]">Prioridad de esta semana</p>
      <ol className="mt-4 space-y-3">
        {resumen?.top(3).map(r => (
          <li key={r.cod_provincia} className="flex items-center gap-3 text-[15px] 2xl:text-[18px]">
            <span className="size-2 shrink-0 rounded-full" style={{ background: COLOR_NIVEL[r.nivel], boxShadow: `0 0 8px ${COLOR_NIVEL[r.nivel]}` }} />
            <span className="text-texto">{r.provincia}</span>
            <span className="ml-auto font-medium tabular-nums text-texto">{porcentaje(r.probabilidad)}</span>
          </li>
        ))}
      </ol>
    </div>
  )

  return (
    <Seccion id="datos">
      <Encabezado numero="03" nombre="Datos">Cinco fuentes entran, una prioridad sale</Encabezado>

      {/* Diagrama completo desde 1024 px */}
      <motion.div initial={{ opacity: 0 }} whileInView={{ opacity: 1 }} viewport={{ once: true, amount: 0.2 }} transition={{ duration: 1 }}
        className="tarjeta mt-16 hidden aspect-[16/7] !rounded-[1.75rem] lg:block">
        <div aria-hidden className="pointer-events-none absolute inset-0 rounded-[inherit] bg-[radial-gradient(30%_50%_at_50%_50%,rgb(255_255_255/0.06),transparent_70%)]" />
        <svg viewBox={`0 0 ${ANCHO} ${ALTO}`} className="absolute inset-0 h-full w-full" aria-hidden>
          {ENTRADAS.map((d, i) => (
            <path key={d} d={d} fill="none" stroke="#FFFFFF" strokeWidth="1.3" strokeDasharray="3 6" strokeLinecap="round"
              style={{ opacity: reducido || i === activa ? 0.6 : 0.2, transition: 'opacity 600ms' }} />
          ))}
          {FILAS.map(y => <circle key={y} cx={INICIO} cy={y} r="3.5" fill="#FFFFFF" opacity=".5" />)}
          {SALIDAS.map(d => <path key={d} d={d} fill="none" stroke="#FFFFFF" strokeWidth="1.3" strokeDasharray="3 6" strokeLinecap="round" opacity=".4" />)}
          {/* Puertos: por donde el contenedor recibe y por donde envía */}
          {PUERTOS.map((y, i) => (
            <rect key={y} x={IZQ - 3} y={y - 3} width="6" height="6" rx="1.5" fill="#FFFFFF"
              style={{ opacity: reducido || i === activa ? 0.9 : 0.35, transition: 'opacity 600ms' }} />
          ))}
          {[-1, 0, 1].map(k => <rect key={k} x={DER - 3} y={CENTRO.y + k * 36 - 3} width="6" height="6" rx="1.5" fill="#FFFFFF" opacity=".7" />)}
        </svg>
        {!reducido && <Particulas activa={activa} />}

        {FUENTES.map((f, i) => (
          <div key={f.sigla} className="absolute flex -translate-y-1/2 items-center gap-4"
            style={{ left: pct(48, ANCHO), top: pct(FILAS[i], ALTO), width: pct(INICIO - 70, ANCHO) }}>
            <span className={`rotulo grid aspect-square w-[clamp(46px,3.4vw,96px)] shrink-0 place-items-center rounded-full border text-[clamp(8.5px,0.55vw,14px)] transition-colors duration-500 ${i === activa && !reducido ? 'border-white/60 bg-white/[0.1] text-texto shadow-[0_0_24px_rgb(255_255_255/0.18)]' : 'border-white/10 bg-black/60 text-texto-2'}`}>
              {f.sigla}
            </span>
            <span className="min-w-0">
              <span className={`block truncate text-[clamp(13px,0.85vw,21px)] transition-colors duration-500 ${i === activa && !reducido ? 'text-texto' : 'text-texto-2'}`}>{f.nombre}</span>
              <span className="mt-0.5 block truncate text-[clamp(13px,0.8vw,19px)] text-texto-2">{f.detalle}</span>
            </span>
          </div>
        ))}

        <div className="absolute -translate-x-1/2 -translate-y-1/2" style={{ left: pct(CENTRO.x, ANCHO), top: pct(CENTRO.y, ALTO), width: pct(LADO, ANCHO) }}>
          <Contenedor />
        </div>

        <div className="absolute -translate-y-1/2" style={{ left: pct(DESTINO + 10, ANCHO), top: pct(CENTRO.y, ALTO), width: pct(360, ANCHO) }}>
          {prioridad}
        </div>
      </motion.div>

      {/* Versión apilada para pantallas angostas */}
      <div className="mt-12 space-y-3 lg:hidden">
        {FUENTES.map(f => (
          <div key={f.sigla} className="tarjeta flex items-center gap-4 p-4">
            <span className="rotulo grid size-12 shrink-0 place-items-center rounded-full border border-white/10 text-[9px] text-texto-2">{f.sigla}</span>
            <span>
              <span className="block text-[15px] text-texto">{f.nombre}</span>
              <span className="block text-[14px] text-texto-2">{f.detalle}</span>
            </span>
          </div>
        ))}
        <div className="flex justify-center py-6"><Contenedor className="w-32" /></div>
        {prioridad}
      </div>
    </Seccion>
  )
}
