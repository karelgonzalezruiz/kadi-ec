import { motion, useMotionValue, useReducedMotion, useScroll, useSpring, useTransform } from 'motion/react'
import type { PointerEvent } from 'react'
import { Boton } from '../componentes/Boton'
import { KMetalica } from '../componentes/marca/KMetalica'
import { useDatosLanding } from '../datos/api'
import { resumenSemana } from '../datos/resumen'

const LINEAS = ['Anticipa los brotes de', 'dengue y leptospirosis', 'en Ecuador']
const SALIDA = [0.22, 1, 0.36, 1] as const

/** Primera pantalla: titular, la cifra real de la semana, los dos botones y la K metálica. */
export function Hero({ retraso = 0 }: { retraso?: number }) {
  const datos = useDatosLanding()
  const reducido = useReducedMotion()
  const dengue = datos ? resumenSemana(datos.riesgo.dengue) : null

  // La K se inclina apenas siguiendo el puntero y sube más lento que la página al bajar.
  const px = useMotionValue(0)
  const py = useMotionValue(0)
  const giroY = useSpring(useTransform(px, [-0.5, 0.5], [-7, 7]), { stiffness: 120, damping: 18 })
  const giroX = useSpring(useTransform(py, [-0.5, 0.5], [6, -6]), { stiffness: 120, damping: 18 })
  const { scrollY } = useScroll()
  const subida = useTransform(scrollY, [0, 900], [0, -120])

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
      {/* Charco de luz sobre la cuadrícula, detrás de la K */}
      <div aria-hidden className="pointer-events-none absolute inset-0 bg-[radial-gradient(42%_48%_at_74%_46%,rgb(245_243_238/0.07),transparent_70%)]" />

      <div className="relative mx-auto grid w-full max-w-[max(1680px,80vw)] flex-1 grid-cols-1 items-center gap-10 px-[clamp(20px,5vw,96px)] pb-16 pt-32 lg:grid-cols-12 lg:pt-28">
        <div className="relative z-10 lg:col-span-8">
          <motion.p initial={{ opacity: 0, y: 8 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: retraso, duration: 0.6 }}
            className="rotulo flex items-center gap-3 text-[12px] text-texto-2 2xl:text-[13px]">
            <span className="relative flex size-2">
              <span className="absolute inset-0 animate-ping rounded-full bg-riesgo-alto/60" />
              <span className="relative size-2 rounded-full bg-riesgo-alto" />
            </span>
            Alerta temprana · Ecuador
          </motion.p>

          <h1 className="titular mt-7 text-[clamp(44px,4.8vw,184px)]">
            {LINEAS.map((linea, i) => (
              <span key={linea} className="block overflow-hidden pb-[0.08em]">
                <motion.span className="block" initial={{ y: '105%' }} animate={{ y: 0 }}
                  transition={{ delay: retraso + 0.1 + i * 0.09, duration: 1, ease: SALIDA }}>
                  {i === 1 ? <>dengue y <em className="italic">leptospirosis</em></> : linea}
                </motion.span>
              </span>
            ))}
          </h1>

          <motion.p initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={{ delay: retraso + 0.55, duration: 0.8 }}
            className="mt-8 min-h-[3.2em] max-w-[34em] text-[clamp(17px,1.15vw,30px)] leading-[1.5] text-texto-2">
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
            <Boton href="/dashboard" flecha="→">Ver dashboard</Boton>
            <Boton variante="cristal" href="#fases">Cómo funciona</Boton>
          </motion.div>
        </div>

        <motion.div style={{ y: subida, perspective: 1200 }} className="flex justify-center lg:col-span-4 lg:justify-end">
          <motion.div style={{ rotateX: giroX, rotateY: giroY }}
            initial={{ opacity: 0, scale: 0.94, y: 24 }} animate={{ opacity: 1, scale: 1, y: 0 }}
            transition={{ delay: retraso + 0.2, duration: 1.4, ease: SALIDA }}>
            <KMetalica destello className="w-[min(78vw,clamp(280px,31vw,1000px))]" />
          </motion.div>
        </motion.div>
      </div>

      <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={{ delay: retraso + 1, duration: 0.8 }}
        className="relative border-t border-borde">
        <div className="rotulo mx-auto flex max-w-[max(1680px,80vw)] items-center justify-between gap-6 px-[clamp(20px,5vw,96px)] py-5 text-[11px] text-texto-3 2xl:text-[12.5px]">
          <span className="hidden sm:block">Fuentes: MSP · Sentinel-1 · CHIRPS · Open-Meteo · INEC</span>
          <span className="flex items-center gap-3">
            Desliza
            <span className="relative h-px w-10 overflow-hidden bg-borde">
              <span className="absolute inset-y-0 left-0 w-1/2 animate-[desliza_2.2s_ease-in-out_infinite] bg-texto-2" />
            </span>
          </span>
          <span>{datos ? `Datos al ${datos.fechaDatos}` : ' '}</span>
        </div>
      </motion.div>
    </section>
  )
}
