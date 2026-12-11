import { AnimatePresence, motion, type MotionValue, useMotionValueEvent, useScroll, useTransform } from 'motion/react'
import { useRef, useState } from 'react'
import { irA } from '../componentes/desplazamiento'
import { FASES } from './contenidoFases'
import { aPantalla, LADO, PlacaIsometrica } from './PlacaIsometrica'

const CENTRO_X = 300
const CENTRO_Y = 390
/** Cuánto suben las capas que están por encima de la activa, para dejarla a la vista. */
const APERTURA = 150
const ETIQUETA_X = 640
const SALIDA = [0.22, 1, 0.36, 1] as const

/** Puntos de la cara superior de donde salen las líneas guía de cada tecnología (en el plano de la placa). */
const ANCLAS: [number, number][] = [[230, 40], [215, 130], [150, 225], [120, 60]]

function Capa({ indice, separacion, activa, abierta }: { indice: number; separacion: MotionValue<number>; activa: boolean; abierta: boolean }) {
  // La fase 01 queda abajo y la 05 arriba: el dato sube de la gaceta al dashboard.
  const y = useTransform(separacion, g => CENTRO_Y + APERTURA / 2 + (2 - indice) * g)
  return (
    <motion.g style={{ x: CENTRO_X, y }}>
      <motion.g animate={{ y: (activa ? -16 : 0) - (abierta ? APERTURA : 0) }} transition={{ type: 'spring', duration: 0.7, bounce: 0.15 }}>
        <PlacaIsometrica indice={indice} activa={activa} />
      </motion.g>
    </motion.g>
  )
}

function Etiquetas({ indice, separacion }: { indice: number; separacion: number }) {
  const fase = FASES[indice]
  const yPlaca = CENTRO_Y + APERTURA / 2 + (2 - indice) * separacion - 16
  return (
    <motion.g key={indice} initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }} transition={{ duration: 0.35 }}>
      {fase.tecnologias.map((t, k) => {
        const [ax, ay] = aPantalla(...ANCLAS[k % ANCLAS.length])
        const x0 = CENTRO_X + ax
        const y0 = yPlaca + ay
        const y1 = yPlaca - 70 + k * 46
        return (
          <g key={t}>
            <circle cx={x0} cy={y0} r="3" fill="#F5F3EE" />
            <motion.path d={`M${x0},${y0} L${ETIQUETA_X - 40},${y1} H${ETIQUETA_X - 8}`} fill="none" stroke="#F5F3EE" strokeOpacity=".45"
              initial={{ pathLength: 0 }} animate={{ pathLength: 1 }} transition={{ delay: 0.1 + k * 0.08, duration: 0.5, ease: SALIDA }} />
            <motion.g initial={{ opacity: 0, x: -6 }} animate={{ opacity: 1, x: 0 }} transition={{ delay: 0.3 + k * 0.08, duration: 0.4 }}>
              <rect x={ETIQUETA_X} y={y1 - 15} width={t.length * 9.2 + 26} height="30" rx="15" fill="#141413" stroke="#F5F3EE" strokeOpacity=".3" />
              <text x={ETIQUETA_X + 13} y={y1 + 5} fontSize="13" fill="#F5F3EE" style={{ fontFamily: 'var(--font-mono)', letterSpacing: '0.04em' }}>{t}</text>
            </motion.g>
          </g>
        )
      })}
    </motion.g>
  )
}

/** Las cinco fases con scroll fijo: a la izquierda la línea de tiempo, a la derecha las capas que se separan. */
export function Fases() {
  const contenedor = useRef<HTMLElement>(null)
  const { scrollYProgress } = useScroll({ target: contenedor, offset: ['start start', 'end end'] })
  const separacion = useTransform(scrollYProgress, [0, 0.14], [28, 72], { clamp: true })
  const [activa, setActiva] = useState(0)
  const [sep, setSep] = useState(28)
  useMotionValueEvent(scrollYProgress, 'change', p => setActiva(Math.min(FASES.length - 1, Math.max(0, Math.floor(p * FASES.length)))))
  useMotionValueEvent(separacion, 'change', setSep)

  return (
    <section id="fases" ref={contenedor} className="relative lg:h-[500vh]">
      {FASES.map((f, i) => (
        <span key={f.numero} id={`fase-${f.numero}`} aria-hidden className="absolute left-0 hidden lg:block" style={{ top: `${i * 100}vh` }} />
      ))}

      <div className="px-[clamp(20px,5vw,96px)] lg:sticky lg:top-0 lg:flex lg:h-dvh lg:items-center">
        <div className="mx-auto grid w-full max-w-[max(1680px,80vw)] grid-cols-1 items-center gap-12 py-24 lg:grid-cols-12 lg:py-0">
          <div className="lg:col-span-5">
            <p className="rotulo flex items-center gap-3 text-[12px] text-texto-3 2xl:text-[13px]">
              <span className="h-px w-8 bg-borde" aria-hidden />03 · Fases
            </p>
            <h2 className="titular mt-6 max-w-[11em] text-[clamp(34px,3.2vw,104px)]">De la gaceta a la alerta, en cinco capas</h2>

            <ol className="relative mt-12 hidden lg:block">
              <span aria-hidden className="absolute bottom-3 left-[5px] top-3 w-px bg-borde" />
              {FASES.map((f, i) => {
                const es = i === activa
                return (
                  <li key={f.numero} className="relative pl-10">
                    <span aria-hidden className={`absolute left-0 top-[14px] size-[11px] rounded-full border transition-all duration-500 ${es ? 'border-texto bg-texto shadow-[0_0_0_6px_rgb(245_243_238/0.08),0_0_22px_rgb(245_243_238/0.45)]' : 'border-texto-3 bg-fondo'}`} />
                    <button type="button" onClick={() => irA(`fase-${f.numero}`)}
                      className={`rotulo flex items-baseline gap-3 py-2.5 text-left text-[12px] transition-colors duration-300 2xl:text-[13.5px] ${es ? 'text-texto' : 'text-texto-3 hover:text-texto-2'}`}>
                      <span>{f.numero}</span><span>{f.nombre}</span>
                    </button>
                    <AnimatePresence initial={false}>
                      {es && (
                        <motion.div initial={{ height: 0, opacity: 0 }} animate={{ height: 'auto', opacity: 1 }} exit={{ height: 0, opacity: 0 }}
                          transition={{ duration: 0.45, ease: SALIDA }} className="overflow-hidden">
                          <p className="max-w-[34em] pb-3 text-[clamp(15px,0.95vw,22px)] leading-relaxed text-texto-2">{f.texto}</p>
                          <p className="flex flex-wrap gap-2 pb-5">
                            {f.tecnologias.map(t => (
                              <span key={t} className="rotulo rounded-full border border-borde px-3 py-1 text-[10.5px] text-texto-2 2xl:text-[12px]">{t}</span>
                            ))}
                          </p>
                        </motion.div>
                      )}
                    </AnimatePresence>
                  </li>
                )
              })}
            </ol>
          </div>

          <div className="hidden lg:col-span-7 lg:block">
            <svg viewBox="0 0 920 780" className="h-auto max-h-[86dvh] w-full" role="img"
              aria-label={`Capas del sistema; resaltada la fase ${FASES[activa].numero}, ${FASES[activa].nombre}`}>
              {FASES.map((f, i) => <Capa key={f.numero} indice={i} separacion={separacion} activa={i === activa} abierta={i > activa} />)}
              <AnimatePresence mode="wait">
                <Etiquetas key={activa} indice={activa} separacion={sep} />
              </AnimatePresence>
            </svg>
          </div>

          {/* Pantallas angostas: cada fase con su placa, una debajo de otra */}
          <ol className="space-y-14 lg:hidden">
            {FASES.map((f, i) => (
              <li key={f.numero}>
                <svg viewBox={`${-LADO} ${-LADO * 0.6} ${LADO * 2} ${LADO * 1.2}`} className="mx-auto w-[min(80vw,380px)]" aria-hidden>
                  <PlacaIsometrica indice={i} activa />
                </svg>
                <p className="rotulo mt-6 text-[12px] text-texto">{f.numero} · {f.nombre}</p>
                <p className="mt-2 text-[15px] leading-relaxed text-texto-2">{f.texto}</p>
                <p className="rotulo mt-3 text-[11px] text-texto-3">{f.tecnologias.join(' · ')}</p>
              </li>
            ))}
          </ol>
        </div>
      </div>
    </section>
  )
}
