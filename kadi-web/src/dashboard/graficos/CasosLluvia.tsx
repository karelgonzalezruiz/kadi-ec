import { scaleLinear } from 'd3-scale'
import { area, curveMonotoneX, line } from 'd3-shape'
import { motion, useReducedMotion } from 'motion/react'
import { type PointerEvent, useId, useRef, useState } from 'react'
import { marcasAlineadas } from '../../datos/ejes'
import { numero } from '../../datos/formato'
import type { PuntoSerieCompleto } from '../datos/tipos'
import { Burbuja, FilaBurbuja, indiceEn, Rejilla } from './base'
import { COLOR, useTamano } from './util'

const M = { arriba: 14, derecha: 54, abajo: 26, izquierda: 44 }

/** Marcas «bonitas» para un eje de 0 a max. */
export function marcas(max: number, cuantas = 4) {
  return scaleLinear().domain([0, max]).nice(cuantas).ticks(cuantas)
}

/**
 * Casos semanales en barras (rojas en brote, rayadas si la semana es estimada), lluvia en área azul con su propio eje
 * y la línea del umbral endémico. El cursor resalta la semana y muestra sus cifras.
 */
export function CasosLluvia({ serie }: { serie: PuntoSerieCompleto[] }) {
  const caja = useRef<HTMLDivElement>(null)
  const { ancho, alto } = useTamano(caja)
  const reducido = useReducedMotion()
  const id = useId().replace(/[^a-zA-Z0-9]/g, '')
  const [indice, setIndice] = useState<number | null>(null)

  const n = serie.length
  const ancho0 = Math.max(M.izquierda + 1, ancho - M.derecha)
  const paso = (ancho0 - M.izquierda) / Math.max(1, n)
  const maxCasos = Math.max(1, ...serie.map(p => Math.max(p.casos, p.umbral)))
  const maxLluvia = Math.max(1, ...serie.map(p => p.lluvia_mm ?? 0))
  const marcasCasos = marcas(maxCasos)
  const y = scaleLinear().domain([0, marcasCasos.at(-1) ?? maxCasos]).range([alto - M.abajo, M.arriba])
  // La lluvia usa los mismos tramos que los casos: cada rótulo en mm cae sobre una línea de la rejilla
  const marcasLluvia = marcasAlineadas(maxLluvia, marcasCasos.length - 1)
  const yLluvia = scaleLinear().domain([0, marcasLluvia.at(-1) ?? maxLluvia]).range([alto - M.abajo, M.arriba])
  const xc = (i: number) => M.izquierda + paso * (i + 0.5)
  const lluvia = area<PuntoSerieCompleto>().x((_, i) => xc(i)).y0(alto - M.abajo).y1(p => yLluvia(p.lluvia_mm ?? 0)).curve(curveMonotoneX)
  const lluviaLinea = line<PuntoSerieCompleto>().x((_, i) => xc(i)).y(p => yLluvia(p.lluvia_mm ?? 0)).curve(curveMonotoneX)
  const umbral = line<PuntoSerieCompleto>().x((_, i) => xc(i)).y(p => y(p.umbral)).curve(curveMonotoneX)
  const mover = (e: PointerEvent) => {
    const r = caja.current?.getBoundingClientRect()
    if (r) setIndice(indiceEn(e.clientX - r.left - paso / 2, M.izquierda, paso || 1, n))
  }
  const punto = indice != null ? serie[indice] : null

  return (
    <div ref={caja} className="relative h-full min-h-[16rem] w-full" onPointerMove={mover} onPointerLeave={() => setIndice(null)}>
      {ancho > 0 && n > 0 && (
        <svg width={ancho} height={alto} className="block" role="img" aria-label="Casos semanales y lluvia">
          <defs>
            <linearGradient id={`ll${id}`} x1="0" x2="0" y1="0" y2="1">
              <stop offset="0" stopColor={COLOR.azul} stopOpacity="0.45" />
              <stop offset="1" stopColor={COLOR.azul} stopOpacity="0.02" />
            </linearGradient>
            <pattern id={`ra${id}`} width="4" height="4" patternUnits="userSpaceOnUse" patternTransform="rotate(45)">
              <rect width="4" height="4" fill="rgb(255 255 255 / 0.1)" />
              <line x1="0" y1="0" x2="0" y2="4" stroke="#fff" strokeWidth="1.6" />
            </pattern>
          </defs>
          <Rejilla marcas={marcasCasos} y={y} x0={M.izquierda} x1={ancho0} formato={v => numero(v)} />
          {marcasLluvia.map(m => (
            <text key={m} x={ancho0 + 8} y={yLluvia(m)} dy="0.32em" className="cifra text-[11px]" fill={COLOR.azul} opacity={0.8}>{numero(m)} mm</text>
          ))}

          <motion.path d={lluvia(serie) ?? ''} fill={`url(#ll${id})`} initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={{ duration: 0.9, delay: 0.5 }} />
          <motion.path d={lluviaLinea(serie) ?? ''} fill="none" stroke={COLOR.azul} strokeWidth={1.5}
            initial={reducido ? false : { pathLength: 0 }} animate={{ pathLength: 1 }} transition={{ duration: 1.2, delay: 0.4 }} />

          {serie.map((p, i) => {
            const h = Math.max(1.5, alto - M.abajo - y(p.casos))
            const activa = indice === i
            const fill = p.estimada ? `url(#ra${id})` : p.brote ? COLOR.rojo : '#fff'
            return (
              <motion.rect key={`${p.anio}-${p.semana}`} x={xc(i) - paso * 0.32} width={Math.max(1, paso * 0.64)} y={alto - M.abajo - h} height={h} rx={Math.min(2, paso * 0.2)}
                fill={fill} fillOpacity={p.brote || p.estimada ? 1 : 0.82} opacity={indice != null && !activa ? 0.45 : 1}
                style={{ transformBox: 'fill-box', transformOrigin: 'bottom', transition: 'opacity 150ms' }}
                initial={reducido ? false : { scaleY: 0 }} animate={{ scaleY: 1 }}
                transition={{ duration: 0.6, delay: Math.min(i * 0.008, 0.5), ease: [0.22, 1, 0.36, 1] }} />
            )
          })}

          <motion.path d={umbral(serie) ?? ''} fill="none" stroke={COLOR.amarillo} strokeWidth={1.5} strokeDasharray="5 4"
            initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={{ duration: 0.6, delay: 0.8 }} />

          {serie.map((p, i) => (p.semana === 1 || (n <= 60 && p.semana % 13 === 0 && i > 2)) && (
            <text key={i} x={xc(i)} y={alto - 6} textAnchor="middle" className="cifra fill-tinta-3 text-[11px]">{p.semana === 1 ? p.anio : `S${p.semana}`}</text>
          ))}
          {indice != null && <line x1={xc(indice)} x2={xc(indice)} y1={M.arriba} y2={alto - M.abajo} stroke="rgb(255 255 255 / 0.2)" pointerEvents="none" />}
        </svg>
      )}
      {punto && indice != null && (
        <Burbuja x={xc(indice)} y={8} ancho={ancho}>
          <p className="cifra text-[0.68rem] text-tinta-3">Semana {punto.semana} · {punto.anio}{punto.estimada ? ' · estimada' : ''}</p>
          <FilaBurbuja color={punto.brote ? COLOR.rojo : '#fff'} nombre={punto.brote ? 'Casos (brote)' : 'Casos'} valor={numero(punto.casos)} />
          <FilaBurbuja color={COLOR.amarillo} trazo="punteada" nombre="Umbral endémico" valor={numero(punto.umbral)} />
          <FilaBurbuja color={COLOR.azul} trazo="linea" nombre="Lluvia" valor={punto.lluvia_mm != null ? `${numero(punto.lluvia_mm, 1)} mm` : '—'} />
        </Burbuja>
      )}
    </div>
  )
}
