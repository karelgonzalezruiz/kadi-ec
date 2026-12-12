import { AnimatePresence, motion, type MotionValue, useMotionValueEvent, useScroll, useTransform } from 'motion/react'
import { useRef, useState } from 'react'
import { irA } from '../componentes/desplazamiento'
import { Encabezado } from '../componentes/Seccion'
import { FASES } from './contenidoFases'
import { LOGOS } from './logos'
import { ANCLAS, aPantalla, LADO, PlacaIsometrica } from './PlacaIsometrica'

const CENTRO_X = 300
const CENTRO_Y = 390
/** Cuánto suben las capas que están por encima de la activa, para dejarla a la vista. */
const APERTURA = 150
const ETIQUETA_X = 640
const SALIDA = [0.22, 1, 0.36, 1] as const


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

/** Las dos tecnologías de la capa activa: cada línea sale de la pieza que la representa sobre la placa. */
function Etiquetas({ indice, separacion }: { indice: number; separacion: number }) {
  const fase = FASES[indice]
  const yPlaca = CENTRO_Y + APERTURA / 2 + (2 - indice) * separacion - 16
  // La etiqueta de arriba va con la pieza que queda más arriba en pantalla, para que las líneas no se crucen.
  const filas = fase.tecnologias
    .map((t, k) => { const [ax, ay] = aPantalla(...ANCLAS[indice][k]); return { t, x0: CENTRO_X + ax, y0: yPlaca + ay } })
    .sort((a, b) => a.y0 - b.y0)
  return (
    <motion.g key={indice} initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }} transition={{ duration: 0.35 }}>
      {filas.map(({ t, x0, y0 }, k) => {
        const y1 = yPlaca - 56 + k * 64
        return (
          <g key={t.nombre}>
            <circle cx={x0} cy={y0} r="9" fill="none" stroke={fase.color} strokeOpacity=".45" />
            <circle cx={x0} cy={y0} r="4" fill={fase.color} />
            <motion.path d={`M${x0},${y0} L${ETIQUETA_X - 40},${y1} H${ETIQUETA_X - 8}`} fill="none" stroke="#FFFFFF" strokeOpacity=".45"
              initial={{ pathLength: 0 }} animate={{ pathLength: 1 }} transition={{ delay: 0.1 + k * 0.08, duration: 0.5, ease: SALIDA }} />
            <motion.g initial={{ opacity: 0, x: -6 }} animate={{ opacity: 1, x: 0 }} transition={{ delay: 0.3 + k * 0.08, duration: 0.4 }}>
              <g transform={`translate(${ETIQUETA_X},${y1 - 9}) scale(${18 / 24})`}>
                {t.logo === 'pdf'
                  ? <path d={LOGOS.pdf} fill="none" stroke="#FFFFFF" strokeWidth="1.8" strokeLinejoin="round" />
                  : <path d={LOGOS[t.logo]} fill="#FFFFFF" />}
              </g>
              <text x={ETIQUETA_X + 28} y={y1 + 5.5} fontSize="16" fill="#FFFFFF" style={{ fontFamily: 'var(--font-texto)' }}>{t.nombre}</text>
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

      <div className="px-[clamp(20px,4vw,80px)] lg:sticky lg:top-0 lg:flex lg:h-dvh lg:items-center">
        <div className="mx-auto grid w-full max-w-[max(1920px,88vw)] grid-cols-1 items-center gap-12 py-24 lg:grid-cols-12 lg:py-0">
          <div className="lg:col-span-5">
            <Encabezado numero="04" nombre="Fases" alinear="izquierda">De la gaceta a la alerta, en cinco capas</Encabezado>

            <ol className="relative mt-12 hidden lg:block">
              <span aria-hidden className="absolute bottom-3 left-[5px] top-3 w-px bg-white/10" />
              {FASES.map((f, i) => {
                const es = i === activa
                return (
                  <li key={f.numero} className="relative pl-10">
                    <span aria-hidden className={`absolute left-0 top-[14px] size-[11px] rounded-full border transition-all duration-500 ${es ? '' : 'border-texto-3 bg-fondo'}`}
                      style={es ? { background: f.color, borderColor: f.color, boxShadow: `0 0 0 4px #000, 0 0 0 5px ${f.color}99, 0 0 22px ${f.color}66` } : undefined} />
                    <button type="button" onClick={() => irA(`fase-${f.numero}`)}
                      className={`flex items-baseline gap-3 py-2 text-left text-[16px] transition-colors duration-300 2xl:text-[18px] ${es ? 'text-texto' : 'text-texto-3 hover:text-texto-2'}`}>
                      <span className="tabular-nums">{f.numero}</span><span>{f.nombre}</span>
                    </button>
                    <AnimatePresence initial={false}>
                      {es && (
                        <motion.div initial={{ height: 0, opacity: 0 }} animate={{ height: 'auto', opacity: 1 }} exit={{ height: 0, opacity: 0 }}
                          transition={{ duration: 0.45, ease: SALIDA }} className="overflow-hidden">
                          <p className="max-w-[34em] pb-5 text-[clamp(15px,0.95vw,22px)] leading-relaxed text-texto-2">{f.texto}</p>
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
                <p className="mt-6 text-[17px] text-texto"><span className="tabular-nums text-texto-3">{f.numero}</span>&nbsp;&nbsp;{f.nombre}</p>
                <p className="mt-2 text-[15px] leading-relaxed text-texto-2">{f.texto}</p>
              </li>
            ))}
          </ol>
        </div>
      </div>
    </section>
  )
}
