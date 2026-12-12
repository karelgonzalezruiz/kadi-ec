import { scaleLinear } from 'd3-scale'
import { line } from 'd3-shape'
import { motion, useReducedMotion } from 'motion/react'
import { type PointerEvent, useRef, useState } from 'react'
import { numero } from '../../datos/formato'
import type { ConjuntoCurvas, PuntoCurva } from '../datos/tipos'
import { Burbuja, FilaBurbuja } from './base'
import { COLOR, useTamano } from './util'

const M = { arriba: 14, derecha: 20, abajo: 34, izquierda: 44 }
const pct = (v: number) => `${numero(v * 100, 0)} %`

/**
 * Recall y precisión según el umbral desde el que el sistema avisa: al subir el umbral acierta más, pero deja pasar
 * brotes. La línea amarilla marca el umbral que usa KADI.
 */
export function Umbral({ conjunto }: { conjunto: ConjuntoCurvas }) {
  const caja = useRef<HTMLDivElement>(null)
  const { ancho, alto } = useTamano(caja)
  const reducido = useReducedMotion()
  const [punto, setPunto] = useState<PuntoCurva | null>(null)
  const puntos = [...conjunto.puntos].filter(p => p.umbral <= 0.9).sort((a, b) => a.umbral - b.umbral)
  const x = scaleLinear().domain([0, 0.9]).range([M.izquierda, ancho - M.derecha])
  const y = scaleLinear().domain([0, 1]).range([alto - M.abajo, M.arriba])
  const recall = line<PuntoCurva>().x(p => x(p.umbral)).y(p => y(p.recall))(puntos) ?? ''
  const precision = line<PuntoCurva>().x(p => x(p.umbral)).y(p => y(p.precision))(puntos) ?? ''
  const op = conjunto.operacion
  const mover = (e: PointerEvent) => {
    const r = caja.current?.getBoundingClientRect()
    if (!r || !puntos.length) return
    const v = x.invert(e.clientX - r.left)
    if (v < -0.02 || v > 0.92) { setPunto(null); return }
    setPunto(puntos.reduce((m, p) => Math.abs(p.umbral - v) < Math.abs(m.umbral - v) ? p : m, puntos[0]))
  }

  return (
    <div ref={caja} className="relative h-full w-full" onPointerMove={mover} onPointerLeave={() => setPunto(null)}>
      {ancho > 0 && (
        <svg width={ancho} height={alto} className="block" role="img" aria-label="Recall y precisión según el umbral de aviso">
          {[0, 0.25, 0.5, 0.75, 1].map(v => (
            <g key={v}>
              <line x1={x(0)} x2={x(0.9)} y1={y(v)} y2={y(v)} stroke="rgb(255 255 255 / 0.06)" />
              <text x={x(0) - 8} y={y(v)} dy="0.32em" textAnchor="end" className="cifra fill-tinta-3 text-[11px]">{pct(v)}</text>
            </g>
          ))}
          {[0, 0.15, 0.3, 0.5, 0.7, 0.9].map(v => (
            <text key={v} x={x(v)} y={y(0) + 16} textAnchor="middle" className="cifra fill-tinta-3 text-[11px]">{pct(v)}</text>
          ))}
          <text x={x(0.45)} y={y(0) + 31} textAnchor="middle" className="fill-tinta-3 text-[10.5px]">Avisar cuando la probabilidad pase de…</text>

          <line x1={x(op.umbral)} x2={x(op.umbral)} y1={y(0)} y2={y(1)} stroke={COLOR.amarillo} strokeDasharray="4 4" />
          <text x={x(op.umbral) + 6} y={y(1) + 10} className="text-[10.5px]" fill={COLOR.amarillo}>KADI avisa desde {pct(op.umbral)}</text>

          <motion.path key={`r${conjunto.conjunto}`} d={recall} fill="none" stroke="#fff" strokeWidth={2.2} strokeLinejoin="round"
            initial={reducido ? false : { pathLength: 0 }} animate={{ pathLength: 1 }} transition={{ duration: 1.1, ease: [0.22, 1, 0.36, 1] }} />
          <motion.path key={`p${conjunto.conjunto}`} d={precision} fill="none" stroke={COLOR.azul} strokeWidth={2.2} strokeLinejoin="round"
            initial={reducido ? false : { pathLength: 0 }} animate={{ pathLength: 1 }} transition={{ duration: 1.1, delay: 0.15, ease: [0.22, 1, 0.36, 1] }} />

          {punto && (
            <g pointerEvents="none">
              <line x1={x(punto.umbral)} x2={x(punto.umbral)} y1={y(0)} y2={y(1)} stroke="rgb(255 255 255 / 0.25)" strokeDasharray="2 3" />
              <circle cx={x(punto.umbral)} cy={y(punto.recall)} r={4.5} fill="#000" stroke="#fff" strokeWidth={2} />
              <circle cx={x(punto.umbral)} cy={y(punto.precision)} r={4.5} fill="#000" stroke={COLOR.azul} strokeWidth={2} />
            </g>
          )}
        </svg>
      )}
      {punto && (
        <Burbuja x={x(punto.umbral)} y={Math.min(y(punto.recall), y(punto.precision)) - 8} ancho={ancho}>
          <p className="cifra text-[0.68rem] text-tinta-3">Avisar desde {pct(punto.umbral)}</p>
          <FilaBurbuja color="#fff" nombre="Brotes avisados" valor={pct(punto.recall)} />
          <FilaBurbuja color={COLOR.azul} nombre="Avisos acertados" valor={pct(punto.precision)} />
        </Burbuja>
      )}
    </div>
  )
}
