import { scaleLinear } from 'd3-scale'
import { area, curveMonotoneX, line } from 'd3-shape'
import { motion, useReducedMotion } from 'motion/react'
import { type PointerEvent, useId, useRef, useState } from 'react'
import { numero } from '../../datos/formato'
import { Burbuja, FilaBurbuja, indiceEn } from './base'
import { marcas } from './CasosLluvia'
import { useTamano } from './util'

export interface SerieDoble { nombre: string; color: string; valores: number[] }

const M = { arriba: 12, derecha: 44, abajo: 24, izquierda: 48 }

/**
 * Dos series con escalas propias (izquierda y derecha) en áreas degradadas, como «Revenue vs costs»: una guía vertical
 * sigue al cursor con las dos cifras y un punto en cada curva.
 */
export function DosSeries({ etiquetas, a, b }: { etiquetas: { texto: string; eje?: string }[]; a: SerieDoble; b: SerieDoble }) {
  const caja = useRef<HTMLDivElement>(null)
  const { ancho, alto } = useTamano(caja)
  const reducido = useReducedMotion()
  const id = useId().replace(/[^a-zA-Z0-9]/g, '')
  const [indice, setIndice] = useState<number | null>(null)
  const n = Math.min(a.valores.length, b.valores.length)
  const x = scaleLinear().domain([0, Math.max(1, n - 1)]).range([M.izquierda, ancho - M.derecha])
  const ma = marcas(Math.max(1, ...a.valores)), mb = marcas(Math.max(1, ...b.valores))
  const ya = scaleLinear().domain([0, ma.at(-1) ?? 1]).range([alto - M.abajo, M.arriba])
  const yb = scaleLinear().domain([0, mb.at(-1) ?? 1]).range([alto - M.abajo, M.arriba])
  const capa = (s: SerieDoble, y: (v: number) => number) => ({
    linea: line<number>().x((_, i) => x(i)).y(y).curve(curveMonotoneX)(s.valores.slice(0, n)) ?? '',
    area: area<number>().x((_, i) => x(i)).y0(alto - M.abajo).y1(y).curve(curveMonotoneX)(s.valores.slice(0, n)) ?? '',
  })
  const capas = [{ s: a, y: ya, ...capa(a, ya) }, { s: b, y: yb, ...capa(b, yb) }]
  const mover = (e: PointerEvent) => {
    const r = caja.current?.getBoundingClientRect()
    if (r) setIndice(indiceEn(e.clientX - r.left, M.izquierda, (x(1) - x(0)) || 1, n))
  }

  return (
    <div ref={caja} className="relative h-full w-full" onPointerMove={mover} onPointerLeave={() => setIndice(null)}>
      {ancho > 0 && n > 1 && (
        <svg width={ancho} height={alto} className="block" role="img" aria-label={`${a.nombre} y ${b.nombre} por semana`}>
          <defs>
            {capas.map((c, i) => (
              <linearGradient key={i} id={`d${id}${i}`} x1="0" x2="0" y1="0" y2="1">
                <stop offset="0" stopColor={c.s.color} stopOpacity="0.32" />
                <stop offset="1" stopColor={c.s.color} stopOpacity="0" />
              </linearGradient>
            ))}
          </defs>
          {ma.map(m => (
            <g key={m}>
              <line x1={M.izquierda} x2={ancho - M.derecha} y1={ya(m)} y2={ya(m)} stroke="rgb(255 255 255 / 0.06)" />
              <text x={M.izquierda - 8} y={ya(m)} dy="0.32em" textAnchor="end" className="cifra text-[11px]" fill={a.color} opacity={0.75}>{numero(m)}</text>
            </g>
          ))}
          {mb.map(m => (
            <text key={m} x={ancho - M.derecha + 8} y={yb(m)} dy="0.32em" className="cifra text-[11px]" fill={b.color} opacity={0.85}>{numero(m)}</text>
          ))}
          {etiquetas.map((e, i) => e.eje && (
            <text key={i} x={x(i)} y={alto - 6} textAnchor="middle" className="cifra fill-tinta-3 text-[11px]">{e.eje}</text>
          ))}
          {capas.map((c, i) => (
            <g key={i}>
              <motion.path d={c.area} fill={`url(#d${id}${i})`} initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={{ duration: 0.8, delay: 0.4 + i * 0.2 }} />
              <motion.path d={c.linea} fill="none" stroke={c.s.color} strokeWidth={1.8} strokeLinejoin="round"
                initial={reducido ? false : { pathLength: 0 }} animate={{ pathLength: 1 }} transition={{ duration: 1.2, delay: i * 0.2, ease: [0.22, 1, 0.36, 1] }} />
            </g>
          ))}
          {indice != null && (
            <g pointerEvents="none">
              <line x1={x(indice)} x2={x(indice)} y1={M.arriba} y2={alto - M.abajo} stroke="rgb(255 255 255 / 0.3)" strokeDasharray="2 3" />
              {capas.map((c, i) => <circle key={i} cx={x(indice)} cy={c.y(c.s.valores[indice])} r={4.5} fill="#000" stroke={c.s.color} strokeWidth={2} />)}
            </g>
          )}
        </svg>
      )}
      {indice != null && (
        <Burbuja x={x(indice)} y={6} ancho={ancho}>
          <p className="cifra text-[0.68rem] text-tinta-3">{etiquetas[indice]?.texto}</p>
          {capas.map((c, i) => <FilaBurbuja key={i} color={c.s.color} nombre={c.s.nombre} valor={numero(c.s.valores[indice])} />)}
        </Burbuja>
      )}
    </div>
  )
}
