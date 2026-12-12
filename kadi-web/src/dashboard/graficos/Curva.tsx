import { scaleLinear } from 'd3-scale'
import { area, line } from 'd3-shape'
import { motion, useReducedMotion } from 'motion/react'
import { type PointerEvent, useId, useRef, useState } from 'react'
import { numero } from '../../datos/formato'
import type { ConjuntoCurvas, PuntoCurva } from '../datos/tipos'
import { Burbuja, FilaBurbuja } from './base'
import { COLOR, useTamano } from './util'

const M = { arriba: 12, derecha: 14, abajo: 34, izquierda: 44 }
const pct = (v: number) => `${numero(v * 100, 0)} %`

/**
 * Curva ROC (falsos positivos contra recall) o precisión-recall, con la línea del azar y el punto desde el que el
 * sistema avisa. El cursor recorre la curva y muestra el umbral de cada punto.
 */
export function Curva({ conjunto, tipo }: { conjunto: ConjuntoCurvas; tipo: 'roc' | 'pr' }) {
  const caja = useRef<HTMLDivElement>(null)
  const { ancho, alto } = useTamano(caja)
  const reducido = useReducedMotion()
  const id = useId().replace(/[^a-zA-Z0-9]/g, '')
  const [punto, setPunto] = useState<PuntoCurva | null>(null)
  const lado = Math.max(0, Math.min(ancho - M.izquierda - M.derecha, alto - M.arriba - M.abajo))
  const x0 = M.izquierda + (ancho - M.izquierda - M.derecha - lado) / 2
  const x = scaleLinear().domain([0, 1]).range([x0, x0 + lado])
  const y = scaleLinear().domain([0, 1]).range([M.arriba + lado, M.arriba])
  const ex = (p: PuntoCurva) => tipo === 'roc' ? p.fpr : p.recall
  const ey = (p: PuntoCurva) => tipo === 'roc' ? p.recall : p.precision
  const puntos = [...conjunto.puntos].sort((a, b) => ex(a) - ex(b))
  const trazo = line<PuntoCurva>().x(p => x(ex(p))).y(p => y(ey(p)))(puntos) ?? ''
  const relleno = area<PuntoCurva>().x(p => x(ex(p))).y0(y(0)).y1(p => y(ey(p)))(puntos) ?? ''
  const op = conjunto.operacion
  const mover = (e: PointerEvent) => {
    const r = caja.current?.getBoundingClientRect()
    if (!r) return
    const v = x.invert(e.clientX - r.left)
    if (v < -0.03 || v > 1.03) { setPunto(null); return }
    setPunto(puntos.reduce((m, p) => Math.abs(ex(p) - v) < Math.abs(ex(m) - v) ? p : m, puntos[0]))
  }

  return (
    <div ref={caja} className="relative h-full w-full" onPointerMove={mover} onPointerLeave={() => setPunto(null)}>
      {lado > 0 && (
        <svg width={ancho} height={alto} className="block" role="img" aria-label={tipo === 'roc' ? 'Curva ROC' : 'Curva precisión-recall'}>
          <defs>
            <linearGradient id={`c${id}`} x1="0" x2="0" y1="0" y2="1">
              <stop offset="0" stopColor="#fff" stopOpacity="0.14" />
              <stop offset="1" stopColor="#fff" stopOpacity="0.01" />
            </linearGradient>
          </defs>
          {[0, 0.25, 0.5, 0.75, 1].map(v => (
            <g key={v}>
              <line x1={x(0)} x2={x(1)} y1={y(v)} y2={y(v)} stroke="rgb(255 255 255 / 0.06)" />
              <line x1={x(v)} x2={x(v)} y1={y(0)} y2={y(1)} stroke="rgb(255 255 255 / 0.04)" />
              <text x={x(0) - 8} y={y(v)} dy="0.32em" textAnchor="end" className="mono fill-tinta-3 text-[10px]">{pct(v)}</text>
              <text x={x(v)} y={y(0) + 16} textAnchor="middle" className="mono fill-tinta-3 text-[10px]">{pct(v)}</text>
            </g>
          ))}
          <text x={x(0.5)} y={y(0) + 31} textAnchor="middle" className="fill-tinta-3 text-[10.5px]">{tipo === 'roc' ? 'Falsas alarmas (tasa de falsos positivos)' : 'Brotes avisados (recall)'}</text>
          <text transform={`translate(${x(0) - 36} ${y(0.5)}) rotate(-90)`} textAnchor="middle" className="fill-tinta-3 text-[10.5px]">{tipo === 'roc' ? 'Brotes avisados (recall)' : 'Precisión'}</text>

          {tipo === 'roc'
            ? <line x1={x(0)} y1={y(0)} x2={x(1)} y2={y(1)} stroke={COLOR.grisApagado} strokeDasharray="4 5" />
            : <line x1={x(0)} y1={y(conjunto.prevalencia)} x2={x(1)} y2={y(conjunto.prevalencia)} stroke={COLOR.grisApagado} strokeDasharray="4 5" />}
          <text x={x(1) - 4} y={tipo === 'roc' ? y(0.97) : y(conjunto.prevalencia) - 6} textAnchor="end" className="fill-tinta-3 text-[10px]">azar</text>

          <motion.path key={`${tipo}${conjunto.conjunto}a`} d={relleno} fill={`url(#c${id})`} initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={{ duration: 0.6, delay: 0.4 }} />
          <motion.path key={`${tipo}${conjunto.conjunto}`} d={trazo} fill="none" stroke="#fff" strokeWidth={2.2} strokeLinejoin="round"
            style={{ filter: 'drop-shadow(0 0 6px rgb(255 255 255 / 0.35))' }}
            initial={reducido ? false : { pathLength: 0 }} animate={{ pathLength: 1 }} transition={{ duration: 1.1, ease: [0.22, 1, 0.36, 1] }} />

          <g>
            <circle cx={x(ex(op))} cy={y(ey(op))} r={10} fill={COLOR.amarillo} opacity={0.18} />
            <circle cx={x(ex(op))} cy={y(ey(op))} r={4.5} fill={COLOR.amarillo} stroke="#000" strokeWidth={1.5} />
            <text x={x(ex(op)) + 12} y={y(ey(op)) + (tipo === 'roc' ? 14 : -10)} className="text-[10.5px]" fill={COLOR.amarillo}>avisa desde {pct(op.umbral)}</text>
          </g>
          {punto && (
            <g pointerEvents="none">
              <line x1={x(ex(punto))} x2={x(ex(punto))} y1={y(0)} y2={y(ey(punto))} stroke="rgb(255 255 255 / 0.25)" strokeDasharray="2 3" />
              <circle cx={x(ex(punto))} cy={y(ey(punto))} r={5} fill="#000" stroke="#fff" strokeWidth={2} />
            </g>
          )}
        </svg>
      )}
      {punto && (
        <Burbuja x={x(ex(punto))} y={y(ey(punto)) + 14} ancho={ancho}>
          <p className="mono text-[0.68rem] text-tinta-3">Avisar desde {pct(punto.umbral)}</p>
          <FilaBurbuja color="#fff" nombre="Recall" valor={pct(punto.recall)} />
          <FilaBurbuja color={COLOR.gris} nombre={tipo === 'roc' ? 'Falsas alarmas' : 'Precisión'} valor={pct(tipo === 'roc' ? punto.fpr : punto.precision)} />
        </Burbuja>
      )}
    </div>
  )
}
