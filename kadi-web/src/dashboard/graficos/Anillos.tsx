import { motion, useInView, useReducedMotion } from 'motion/react'
import { useRef } from 'react'
import { porcentaje } from '../../datos/formato'
import type { Nivel } from '../datos/tipos'
import { COLOR_NIVEL, NOMBRE_NIVEL } from './util'

export interface Anillo { clave: string; nombre: string; valor: number; nivel: Nivel }

/** Anillos concéntricos (como Activity Rings): uno por horizonte, del color de su nivel, con brillo en la punta. */
export function Anillos({ anillos, activo, setActivo }: { anillos: Anillo[]; activo: string | null; setActivo: (c: string | null) => void }) {
  const reducido = useReducedMotion()
  const lienzo = useRef<SVGSVGElement>(null)
  const visto = useInView(lienzo, { once: true })
  const grosor = 15, separacion = 4, exterior = 92
  return (
    <div className="flex flex-1 items-center gap-7">
      <svg ref={lienzo} viewBox="-100 -100 200 200" className="aspect-square w-[46%] max-w-[14rem] shrink-0 -rotate-90 overflow-visible" role="img"
        aria-label={anillos.map(a => `${a.nombre}: ${porcentaje(a.valor)}`).join(', ')}>
        {anillos.map((a, i) => {
          const r = exterior - i * (grosor + separacion)
          const color = COLOR_NIVEL[a.nivel]
          const apagado = activo && activo !== a.clave
          return (
            <g key={a.clave} opacity={apagado ? 0.3 : 1} style={{ transition: 'opacity 200ms' }}
              onPointerEnter={() => setActivo(a.clave)} onPointerLeave={() => setActivo(null)} className="cursor-pointer">
              <circle r={r} fill="none" stroke="#fff" strokeOpacity={0.07} strokeWidth={grosor} />
              <motion.circle r={r} fill="none" stroke={color} strokeWidth={grosor} strokeLinecap="round"
                style={{ filter: `drop-shadow(0 0 6px ${color}66)` }}
                initial={reducido ? false : { pathLength: 0 }} animate={{ pathLength: visto || reducido ? Math.max(0.01, a.valor) : 0 }}
                transition={{ duration: 1.3, delay: 0.15 + i * 0.15, ease: [0.22, 1, 0.36, 1] }} />
            </g>
          )
        })}
      </svg>
      <ul className="flex min-w-0 flex-1 flex-col gap-4">
        {anillos.map(a => (
          <li key={a.clave} onPointerEnter={() => setActivo(a.clave)} onPointerLeave={() => setActivo(null)}
            className={`transition-opacity duration-200 ${activo && activo !== a.clave ? 'opacity-35' : ''}`}>
            <p className="text-[0.76rem] text-tinta-3">{a.nombre}</p>
            <p className="mt-0.5 flex items-baseline gap-2">
              <span className="cifra text-[1.5rem] font-medium leading-none tracking-[-0.03em]" style={{ color: COLOR_NIVEL[a.nivel] }}>{porcentaje(a.valor)}</span>
              <span className="text-[0.74rem] text-tinta-2">Riesgo {NOMBRE_NIVEL[a.nivel].toLowerCase()}</span>
            </p>
          </li>
        ))}
      </ul>
    </div>
  )
}
