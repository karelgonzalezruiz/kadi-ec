import { area, curveMonotoneX, line } from 'd3-shape'
import { motion, useReducedMotion } from 'motion/react'
import { useId } from 'react'
import { COLOR } from './util'

const ANCHO = 120
const ALTO = 40

/** Línea con área degradada; el último punto brilla. */
export function MiniArea({ valores, color = COLOR.blanco }: { valores: number[]; color?: string }) {
  const id = useId().replace(/:/g, '')
  const reducido = useReducedMotion()
  if (valores.length < 2) return null
  const max = Math.max(...valores), min = Math.min(...valores)
  const x = (i: number) => (i / (valores.length - 1)) * (ANCHO - 4) + 2
  const y = (v: number) => ALTO - 4 - ((v - min) / (max - min || 1)) * (ALTO - 10)
  const trazo = line<number>().x((_, i) => x(i)).y(y).curve(curveMonotoneX)(valores) ?? ''
  const relleno = area<number>().x((_, i) => x(i)).y0(ALTO).y1(y).curve(curveMonotoneX)(valores) ?? ''
  const ultimo = valores.length - 1
  return (
    <svg viewBox={`0 0 ${ANCHO} ${ALTO}`} className="h-auto w-[7.5rem] min-w-0 overflow-visible" aria-hidden>
      <defs>
        <linearGradient id={`a${id}`} x1="0" x2="0" y1="0" y2="1">
          <stop offset="0" stopColor={color} stopOpacity="0.28" />
          <stop offset="1" stopColor={color} stopOpacity="0" />
        </linearGradient>
      </defs>
      <motion.path d={relleno} fill={`url(#a${id})`} initial={{ opacity: 0 }} whileInView={{ opacity: 1 }} viewport={{ once: true }} transition={{ duration: 0.8, delay: 0.3 }} />
      <motion.path d={trazo} fill="none" stroke={color} strokeWidth={1.5} strokeLinecap="round"
        initial={reducido ? false : { pathLength: 0 }} whileInView={{ pathLength: 1 }} viewport={{ once: true }} transition={{ duration: 1, ease: [0.22, 1, 0.36, 1] }} />
      <circle cx={x(ultimo)} cy={y(valores[ultimo])} r={5} fill={color} opacity={0.18} />
      <circle cx={x(ultimo)} cy={y(valores[ultimo])} r={2.4} fill={color} />
    </svg>
  )
}

/** Barras finas, cada una con su color; crecen desde abajo al entrar. */
export function MiniBarras({ valores, colores, max = Math.max(...valores, 1) }: { valores: number[]; colores: string[]; max?: number }) {
  const reducido = useReducedMotion()
  const paso = ANCHO / valores.length
  return (
    <svg viewBox={`0 0 ${ANCHO} ${ALTO}`} className="h-10 w-[7.5rem]" aria-hidden>
      {valores.map((v, i) => {
        const alto = Math.max(2, (v / max) * (ALTO - 2))
        return (
          <motion.rect key={i} x={i * paso + paso * 0.18} width={paso * 0.64} y={ALTO - alto} height={alto} rx={Math.min(1.5, paso * 0.3)}
            fill={colores[i]} style={{ transformBox: 'fill-box', transformOrigin: 'bottom' }}
            initial={reducido ? false : { scaleY: 0 }} whileInView={{ scaleY: 1 }} viewport={{ once: true }}
            transition={{ duration: 0.6, delay: i * 0.02, ease: [0.22, 1, 0.36, 1] }} />
        )
      })}
    </svg>
  )
}

/** Fila de cuadros, uno por elemento, como una barra de estado. */
export function MiniCuadros({ colores }: { colores: string[] }) {
  return (
    <div className="grid w-[7.5rem] grid-cols-12 gap-[3px]" aria-hidden>
      {colores.map((c, i) => (
        <motion.span key={i} className="aspect-square rounded-[2px]" style={{ background: c }}
          initial={{ opacity: 0, scale: 0.4 }} whileInView={{ opacity: 1, scale: 1 }} viewport={{ once: true }}
          transition={{ duration: 0.3, delay: i * 0.018 }} />
      ))}
    </div>
  )
}

/** Barra horizontal apilada: cuánto pesa cada parte del total. */
export function MiniApilada({ partes }: { partes: { valor: number; color: string }[] }) {
  const total = partes.reduce((t, p) => t + p.valor, 0) || 1
  return (
    <div className="flex h-2.5 w-[7.5rem] gap-[2px] overflow-hidden rounded-full" aria-hidden>
      {partes.filter(p => p.valor > 0).map((p, i) => (
        <motion.span key={i} className="h-full" style={{ background: p.color }}
          initial={{ width: 0 }} whileInView={{ width: `${(p.valor / total) * 100}%` }} viewport={{ once: true }}
          transition={{ duration: 0.8, delay: 0.1 + i * 0.08, ease: [0.22, 1, 0.36, 1] }} />
      ))}
    </div>
  )
}
