import { arc, pie } from 'd3-shape'
import { motion, useInView, useReducedMotion } from 'motion/react'
import { useRef, useState } from 'react'
import { Cifra } from './Cifra'

export interface Porcion { clave: string; nombre: string; valor: number; color: string; detalle?: string }

/**
 * Dona con la cifra total al centro y barras a la derecha (como «Traffic by device»). Al pasar el mouse por una
 * porción o una barra, esa porción se separa y el centro muestra su cifra.
 */
export function Dona({ porciones, total, unidad, vertical = false }: { porciones: Porcion[]; total: number; unidad: string; vertical?: boolean }) {
  const [activa, setActiva] = useState<string | null>(null)
  const reducido = useReducedMotion()
  const lienzo = useRef<SVGSVGElement>(null)
  const visto = useInView(lienzo, { once: true })
  const R = 100, r = 74
  const arcos = pie<Porcion>().value(p => p.valor).sort(null).padAngle(0.025)(porciones.filter(p => p.valor > 0))
  const forma = arc<(typeof arcos)[number]>().innerRadius(r).outerRadius(R).cornerRadius(4)
  const formaActiva = arc<(typeof arcos)[number]>().innerRadius(r - 2).outerRadius(R + 7).cornerRadius(4)
  const enfocada = porciones.find(p => p.clave === activa)

  return (
    <div className={`flex flex-1 items-center ${vertical ? 'flex-col justify-between gap-8 pt-2' : 'gap-7'}`}>
      <div className={`relative aspect-square shrink-0 ${vertical ? 'w-[62%] max-w-[15rem]' : 'w-[44%] max-w-[13rem]'}`}>
        <svg ref={lienzo} viewBox="-110 -110 220 220" className="size-full overflow-visible" role="img"
          aria-label={porciones.map(p => `${p.nombre}: ${p.valor}`).join(', ')}>
          <circle r={(R + r) / 2} fill="none" stroke="rgb(255 255 255 / 0.04)" strokeWidth={R - r} />
          {arcos.map((a, i) => (
            <motion.path key={a.data.clave} d={(activa === a.data.clave ? formaActiva : forma)(a) ?? ''} fill={a.data.color}
              onPointerEnter={() => setActiva(a.data.clave)} onPointerLeave={() => setActiva(null)}
              className="cursor-pointer transition-[d] duration-300"
              style={{ filter: activa === a.data.clave ? `drop-shadow(0 0 12px ${a.data.color}80)` : undefined }}
              initial={reducido ? false : { opacity: 0, scale: 0.85 }}
              animate={visto || reducido ? { opacity: activa && activa !== a.data.clave ? 0.35 : 1, scale: 1 } : { opacity: 0, scale: 0.85 }}
              transition={{ duration: activa === null ? 0.6 : 0.2, delay: activa === null && !reducido ? i * 0.12 : 0, ease: [0.22, 1, 0.36, 1] }} />
          ))}
        </svg>
        <div className="pointer-events-none absolute inset-0 grid place-content-center text-center">
          <Cifra valor={enfocada?.valor ?? total} className="text-[2.2rem] font-medium leading-none tracking-[-0.04em]" />
          <span className="mt-1 text-[0.72rem] text-tinta-3">{enfocada ? enfocada.nombre.toLowerCase() : unidad}</span>
        </div>
      </div>

      <ul className={`flex min-w-0 flex-col gap-4 ${vertical ? 'w-full' : 'flex-1'}`}>
        {porciones.map(p => (
          <li key={p.clave} onPointerEnter={() => setActiva(p.clave)} onPointerLeave={() => setActiva(null)}
            className={`cursor-default transition-opacity duration-200 ${activa && activa !== p.clave ? 'opacity-40' : ''}`}>
            <div className="flex items-baseline justify-between gap-3 text-[0.8rem]">
              <span className="flex items-center gap-2 text-tinta-2">
                <span className="size-2 rounded-full" style={{ background: p.color }} />{p.nombre}
              </span>
              <span className="cifra text-tinta">{p.valor} <span className="text-tinta-3">· {Math.round((p.valor / (total || 1)) * 100)} %</span></span>
            </div>
            <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-white/[0.06]">
              <motion.div className="h-full rounded-full" style={{ background: p.color, originX: 0 }}
                initial={{ scaleX: 0 }} whileInView={{ scaleX: p.valor / (total || 1) }} viewport={{ once: true }}
                transition={{ duration: 0.8, ease: [0.22, 1, 0.36, 1] }} />
            </div>
            {p.detalle && <p className="mt-1.5 truncate text-[0.7rem] text-tinta-3">{p.detalle}</p>}
          </li>
        ))}
      </ul>
    </div>
  )
}
