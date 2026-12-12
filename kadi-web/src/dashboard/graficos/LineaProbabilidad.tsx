import { scaleLinear } from 'd3-scale'
import { area, curveMonotoneX, line } from 'd3-shape'
import { motion, useReducedMotion } from 'motion/react'
import { type PointerEvent, useId, useRef, useState } from 'react'
import { porcentaje } from '../../datos/formato'
import type { PuntoSerieCompleto } from '../datos/tipos'
import { Burbuja, FilaBurbuja, indiceEn, Rejilla } from './base'
import { COLOR, COLOR_NIVEL, useTamano } from './util'

const M = { arriba: 14, derecha: 70, abajo: 26, izquierda: 40 }

/**
 * Probabilidad de brote semana a semana (último año), con el año anterior punteado y las líneas de riesgo medio y
 * alto. El cursor recorre la serie con una guía vertical y un tooltip.
 */
export function LineaProbabilidad({ serie, anterior }: { serie: PuntoSerieCompleto[]; anterior: (PuntoSerieCompleto | undefined)[] }) {
  const caja = useRef<HTMLDivElement>(null)
  const { ancho, alto } = useTamano(caja)
  const reducido = useReducedMotion()
  const id = useId().replace(/[^a-zA-Z0-9]/g, '')
  const [indice, setIndice] = useState<number | null>(null)

  const n = serie.length
  const x = scaleLinear().domain([0, Math.max(1, n - 1)]).range([M.izquierda, Math.max(M.izquierda + 1, ancho - M.derecha)])
  const y = scaleLinear().domain([0, 1]).range([alto - M.abajo, M.arriba])
  const prob = (p: PuntoSerieCompleto | undefined) => p?.probabilidad ?? null
  const trazo = line<PuntoSerieCompleto>().defined(p => prob(p) != null).x((_, i) => x(i)).y(p => y(prob(p) ?? 0)).curve(curveMonotoneX)
  const relleno = area<PuntoSerieCompleto>().defined(p => prob(p) != null).x((_, i) => x(i)).y0(y(0)).y1(p => y(prob(p) ?? 0)).curve(curveMonotoneX)
  const trazoAnterior = line<PuntoSerieCompleto | undefined>().defined(p => prob(p) != null).x((_, i) => x(i)).y(p => y(prob(p) ?? 0)).curve(curveMonotoneX)
  const ultimo = serie[n - 1]
  const mover = (e: PointerEvent) => {
    const r = caja.current?.getBoundingClientRect()
    if (r) setIndice(indiceEn(e.clientX - r.left, M.izquierda, (x(1) - x(0)) || 1, n))
  }
  const punto = indice != null ? serie[indice] : null
  const marcasX = serie.map((p, i) => ({ p, i })).filter(({ p }, i) => p.semana === 1 || (p.semana % 13 === 0 && i > 2 && i < n - 3))

  return (
    <div ref={caja} className="relative h-full min-h-[15rem] w-full" onPointerMove={mover} onPointerLeave={() => setIndice(null)}>
      {ancho > 0 && n > 1 && (
        <svg width={ancho} height={alto} className="block overflow-visible" role="img" aria-label="Probabilidad de brote semana a semana">
          <defs>
            <linearGradient id={`g${id}`} x1="0" x2="0" y1="0" y2="1">
              <stop offset="0" stopColor="#fff" stopOpacity="0.16" />
              <stop offset="1" stopColor="#fff" stopOpacity="0" />
            </linearGradient>
          </defs>
          <Rejilla marcas={[0, 0.25, 0.75, 1]} y={y} x0={M.izquierda} x1={ancho - M.derecha} formato={v => `${v * 100} %`} />
          {([[0.5, COLOR.rojo, 'Alto 50 %'], [0.15, COLOR.amarillo, 'Medio 15 %']] as const).map(([v, c, t]) => (
            <g key={v}>
              <line x1={M.izquierda} x2={ancho - M.derecha} y1={y(v)} y2={y(v)} stroke={c} strokeDasharray="4 5" strokeOpacity={0.9} />
              <text x={ancho - M.derecha + 8} y={y(v)} dy="0.32em" className="cifra text-[11px]" fill={c}>{t}</text>
            </g>
          ))}
          {marcasX.map(({ p, i }) => (
            <text key={i} x={x(i)} y={alto - 6} textAnchor="middle" className="cifra fill-tinta-3 text-[11px]">
              {p.semana === 1 ? p.anio : `S${p.semana}`}
            </text>
          ))}

          <motion.path d={trazoAnterior(anterior) ?? ''} fill="none" stroke={COLOR.gris} strokeWidth={1.3} strokeDasharray="3 4"
            initial={{ opacity: 0 }} animate={{ opacity: 0.7 }} transition={{ duration: 0.6, delay: 0.5 }} />
          <motion.path d={relleno(serie) ?? ''} fill={`url(#g${id})`} initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={{ duration: 0.8, delay: 0.4 }} />
          <motion.path d={trazo(serie) ?? ''} fill="none" stroke="#fff" strokeWidth={2} strokeLinejoin="round"
            style={{ filter: 'drop-shadow(0 0 6px rgb(255 255 255 / 0.35))' }}
            initial={reducido ? false : { pathLength: 0 }} animate={{ pathLength: 1 }} transition={{ duration: 1.2, ease: [0.22, 1, 0.36, 1] }} />

          {ultimo?.probabilidad != null && ultimo.nivel && (
            <g>
              <circle cx={x(n - 1)} cy={y(ultimo.probabilidad)} r={9} fill={COLOR_NIVEL[ultimo.nivel]} opacity={0.2}>
                {!reducido && <animate attributeName="r" values="6;12;6" dur="2.4s" repeatCount="indefinite" />}
              </circle>
              <circle cx={x(n - 1)} cy={y(ultimo.probabilidad)} r={4} fill={COLOR_NIVEL[ultimo.nivel]} stroke="#000" strokeWidth={1.5} />
            </g>
          )}

          {punto && indice != null && (
            <g pointerEvents="none">
              <line x1={x(indice)} x2={x(indice)} y1={M.arriba} y2={alto - M.abajo} stroke="rgb(255 255 255 / 0.25)" />
              {punto.probabilidad != null && <circle cx={x(indice)} cy={y(punto.probabilidad)} r={4.5} fill="#000" stroke="#fff" strokeWidth={2} />}
            </g>
          )}
        </svg>
      )}
      {punto && indice != null && (
        <Burbuja x={x(indice)} y={24} ancho={ancho}>
          <p className="cifra text-[0.68rem] text-tinta-3">Semana {punto.semana} · {punto.anio}</p>
          <FilaBurbuja color="#fff" trazo="linea" nombre="Probabilidad" valor={punto.probabilidad != null ? porcentaje(punto.probabilidad) : '—'} />
          <FilaBurbuja color={COLOR.gris} trazo="punteada" nombre={`${punto.anio - 1}`} valor={anterior[indice]?.probabilidad != null ? porcentaje(anterior[indice]!.probabilidad!) : '—'} />
        </Burbuja>
      )}
    </div>
  )
}
