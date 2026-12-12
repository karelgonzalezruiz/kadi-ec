import { motion, useMotionValue, useReducedMotion, useSpring, useTransform } from 'motion/react'
import type { PointerEvent } from 'react'
import { Boton } from '../componentes/Boton'
import { useDatosLanding } from '../datos/api'
import { resumenSemana } from '../datos/resumen'
import { MaquetaDashboard } from './MaquetaDashboard'

const LINEAS = ['Anticipa los brotes de', 'dengue y leptospirosis', 'en Ecuador']
const SALIDA = [0.22, 1, 0.36, 1] as const

/** Inclinación de la maqueta: apenas de costado, como una pantalla vista desde la izquierda. */
const GIRO_Y = -8
const GIRO_X = 5

/** Primera pantalla: titular, la cifra real de la semana, los dos botones y la maqueta del dashboard. */
export function Hero({ retraso = 0 }: { retraso?: number }) {
  const datos = useDatosLanding()
  const reducido = useReducedMotion()
  const dengue = datos ? resumenSemana(datos.riesgo.dengue) : null

  // La maqueta sigue al puntero un par de grados, sin salir de la inclinación base.
  const px = useMotionValue(0)
  const py = useMotionValue(0)
  const giroY = useSpring(useTransform(px, [-0.5, 0.5], [GIRO_Y - 2, GIRO_Y + 2]), { stiffness: 90, damping: 20 })
  const giroX = useSpring(useTransform(py, [-0.5, 0.5], [GIRO_X + 1.5, GIRO_X - 1.5]), { stiffness: 90, damping: 20 })

  const mover = (e: PointerEvent<HTMLElement>) => {
    if (reducido) return
    const r = e.currentTarget.getBoundingClientRect()
    px.set((e.clientX - r.left) / r.width - 0.5)
    py.set((e.clientY - r.top) / r.height - 0.5)
  }

  const frase = dengue && dengue.frase.charAt(0).toUpperCase() + dengue.frase.slice(1)

  return (
    <section id="inicio" onPointerMove={mover} onPointerLeave={() => { px.set(0); py.set(0) }}
      className="relative flex min-h-dvh flex-col overflow-hidden">
      {/* Luz detrás de la maqueta */}
      <div aria-hidden className="pointer-events-none absolute inset-0 bg-[radial-gradient(40%_50%_at_78%_50%,rgb(255_255_255/0.09),transparent_70%)]" />
      <div aria-hidden className="pointer-events-none absolute inset-x-0 top-0 h-[60%] bg-[radial-gradient(50%_60%_at_50%_0%,rgb(255_255_255/0.05),transparent_70%)]" />

      <div className="relative mx-auto grid w-full max-w-[max(1680px,80vw)] flex-1 grid-cols-1 items-center gap-14 px-[clamp(20px,5vw,96px)] pb-16 pt-32 lg:grid-cols-12 lg:pt-28">
        <div className="relative z-10 lg:col-span-6">
          <h1 className="titular whitespace-nowrap text-[clamp(30px,3.4vw,132px)]">
            {LINEAS.map((linea, i) => (
              <span key={linea} className="block overflow-hidden pb-[0.08em]">
                <motion.span className="block" initial={{ y: '105%' }} animate={{ y: 0 }}
                  transition={{ delay: retraso + 0.1 + i * 0.09, duration: 1, ease: SALIDA }}>
                  {i === 2 ? <span className="text-texto-2">{linea}</span> : linea}
                </motion.span>
              </span>
            ))}
          </h1>

          <motion.p initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={{ delay: retraso + 0.55, duration: 0.8 }}
            className="mt-8 min-h-[3.2em] max-w-[30em] text-[clamp(17px,1.1vw,28px)] leading-[1.5] text-texto-2">
            {dengue ? (
              <>
                <span className="text-texto">{frase}</span> de dengue para la semana {dengue.rango}.
                {' '}Pronóstico de las 24 provincias, con 2 a 4 semanas de anticipación.
                {datos?.respaldo && <span className="text-texto-3"> · Datos al {datos.fechaDatos}.</span>}
              </>
            ) : <span aria-hidden className="invisible">Cargando el pronóstico de la semana.</span>}
          </motion.p>

          <motion.div initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }}
            transition={{ delay: retraso + 0.7, duration: 0.7, ease: SALIDA }}
            className="mt-10 flex flex-wrap gap-3">
            <Boton href="/dashboard" flecha>Ver dashboard</Boton>
            <Boton variante="cristal" href="#fases">Cómo funciona</Boton>
          </motion.div>
        </div>

        {/* La maqueta sale por el borde derecho, como una pantalla que sigue más allá */}
        <div className="relative lg:col-span-6 lg:h-full">
          <div className="lg:absolute lg:left-[2%] lg:top-1/2 lg:w-[min(64vw,1500px)] lg:-translate-y-1/2" style={{ perspective: 2400 }}>
            <motion.div style={reducido ? { rotateY: GIRO_Y, rotateX: GIRO_X } : { rotateY: giroY, rotateX: giroX }}
              className="relative origin-left"
              initial={reducido ? false : { opacity: 0, y: 60 }} animate={{ opacity: 1, y: 0 }}
              transition={{ delay: retraso + 0.25, duration: 1.4, ease: SALIDA }}>
              <MaquetaDashboard />
              {/* Reflejo suave bajo la pantalla */}
              <div aria-hidden className="pointer-events-none absolute -bottom-[8%] left-[6%] right-[6%] h-[16%] rounded-full bg-[rgb(255_255_255/0.08)] blur-[60px]" />
            </motion.div>
          </div>
        </div>
      </div>

      <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={{ delay: retraso + 1, duration: 0.8 }}
        className="relative z-10 border-t border-white/[0.07] bg-black/40 backdrop-blur-md">
        <div className="rotulo mx-auto flex max-w-[max(1680px,80vw)] items-center justify-between gap-6 px-[clamp(20px,5vw,96px)] py-5 text-[11px] text-texto-3 2xl:text-[12.5px]">
          <span className="hidden sm:block">Fuentes: MSP · Sentinel-1 · CHIRPS · Open-Meteo · INEC</span>
          <span className="flex items-center gap-3">
            Desliza
            <span className="relative h-px w-10 overflow-hidden bg-borde">
              <span className="absolute inset-y-0 left-0 w-1/2 animate-[desliza_2.2s_ease-in-out_infinite] bg-texto-2" />
            </span>
          </span>
        </div>
      </motion.div>
    </section>
  )
}
