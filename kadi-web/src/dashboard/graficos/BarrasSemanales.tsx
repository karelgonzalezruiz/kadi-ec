import { scaleLinear } from 'd3-scale'
import { curveMonotoneX, line } from 'd3-shape'
import { motion, useReducedMotion } from 'motion/react'
import { type PointerEvent, useId, useRef } from 'react'
import { marcasAlineadas } from '../../datos/ejes'
import { numero } from '../../datos/formato'
import type { PuntoSerieCompleto } from '../datos/tipos'
import { indiceEn, Rejilla } from './base'
import { marcas } from './CasosLluvia'
import { COLOR, useTamano } from './util'

const M = { arriba: 10, derecha: 54, abajo: 24, izquierda: 48 }

/**
 * Barras de cristal (como «Budgets»): la que está bajo el cursor se enciende en azul y avisa su semana hacia afuera
 * para que la cabecera la muestre.
 */
export function BarrasSemanales({ serie, indice, setIndice }: { serie: PuntoSerieCompleto[]; indice: number | null; setIndice: (i: number | null) => void }) {
  const caja = useRef<HTMLDivElement>(null)
  const { ancho, alto } = useTamano(caja)
  const reducido = useReducedMotion()
  const id = useId().replace(/[^a-zA-Z0-9]/g, '')
  const n = serie.length
  const paso = (ancho - M.izquierda - M.derecha) / Math.max(1, n)
  const marcasY = marcas(Math.max(1, ...serie.map(p => p.casos)))
  const y = scaleLinear().domain([0, marcasY.at(-1) ?? 1]).range([alto - M.abajo, M.arriba])
  const xc = (i: number) => M.izquierda + paso * (i + 0.5)
  const maxLluvia = Math.max(1, ...serie.map(p => p.lluvia_mm ?? 0))
  // La lluvia usa los mismos tramos que los casos: cada rótulo en mm cae sobre una línea de la rejilla
  const marcasLluvia = marcasAlineadas(maxLluvia, marcasY.length - 1)
  const yLluvia = scaleLinear().domain([0, marcasLluvia.at(-1) ?? 1]).range([alto - M.abajo, M.arriba])
  const lluvia = line<PuntoSerieCompleto>().defined(p => p.lluvia_mm != null).x((_, i) => xc(i)).y(p => yLluvia(p.lluvia_mm ?? 0)).curve(curveMonotoneX)
  const mover = (e: PointerEvent) => {
    const r = caja.current?.getBoundingClientRect()
    if (r) setIndice(indiceEn(e.clientX - r.left - paso / 2, M.izquierda, paso || 1, n))
  }

  return (
    <div ref={caja} className="relative h-full w-full" onPointerMove={mover} onPointerLeave={() => setIndice(null)}>
      {ancho > 0 && n > 0 && (
        <svg width={ancho} height={alto} className="block" role="img" aria-label="Casos semanales en todo el país">
          <defs>
            <linearGradient id={`b${id}`} x1="0" x2="0" y1="0" y2="1">
              <stop offset="0" stopColor="#fff" stopOpacity="0.92" />
              <stop offset="1" stopColor="#fff" stopOpacity="0.28" />
            </linearGradient>
            <linearGradient id={`ba${id}`} x1="0" x2="0" y1="0" y2="1">
              <stop offset="0" stopColor="#fff" />
              <stop offset="1" stopColor="#fff" stopOpacity="0.7" />
            </linearGradient>
          </defs>
          <Rejilla marcas={marcasY} y={y} x0={M.izquierda} x1={ancho - M.derecha} formato={v => numero(v)} />
          {serie.map((p, i) => {
            const h = Math.max(2, alto - M.abajo - y(p.casos))
            const activa = indice === i
            return (
              <motion.rect key={`${p.anio}-${p.semana}`} x={xc(i) - paso * 0.34} width={Math.max(1, paso * 0.68)} y={alto - M.abajo - h} height={h}
                rx={Math.min(4, paso * 0.3)} fill={activa ? `url(#ba${id})` : `url(#b${id})`}
                opacity={indice != null && !activa ? 0.5 : 1}
                style={{ transformBox: 'fill-box', transformOrigin: 'bottom', transition: 'opacity 150ms', filter: activa ? 'drop-shadow(0 0 10px rgb(255 255 255 / 0.6))' : undefined }}
                initial={reducido ? false : { scaleY: 0 }} animate={{ scaleY: 1 }}
                transition={{ duration: 0.7, delay: Math.min(i * 0.01, 0.6), ease: [0.22, 1, 0.36, 1] }} />
            )
          })}
          {marcasLluvia.map(m => (
            <text key={m} x={ancho - M.derecha + 8} y={yLluvia(m)} dy="0.32em" className="cifra text-[11px]" fill={COLOR.azul} opacity={0.85}>{numero(m)} mm</text>
          ))}
          <motion.path d={lluvia(serie) ?? ''} fill="none" stroke={COLOR.azul} strokeWidth={1.8} strokeLinejoin="round" pointerEvents="none"
            initial={reducido ? false : { pathLength: 0 }} animate={{ pathLength: 1 }} transition={{ duration: 1.2, delay: 0.5 }} />
          {indice != null && serie[indice]?.lluvia_mm != null && (
            <circle cx={xc(indice)} cy={yLluvia(serie[indice].lluvia_mm!)} r={4} fill="#000" stroke={COLOR.azul} strokeWidth={2} pointerEvents="none" />
          )}
          {serie.map((p, i) => (p.semana === 1 || (n <= 60 && p.semana % 13 === 0 && i > 2)) && (
            <text key={i} x={xc(i)} y={alto - 6} textAnchor="middle" className="cifra fill-tinta-3 text-[11px]">{p.semana === 1 ? p.anio : `S${p.semana}`}</text>
          ))}
        </svg>
      )}
    </div>
  )
}
