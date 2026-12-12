import { scaleLinear } from 'd3-scale'
import { curveMonotoneX, line } from 'd3-shape'
import { motion, useReducedMotion } from 'motion/react'
import { type PointerEvent, useMemo, useRef, useState } from 'react'
import { numero } from '../../datos/formato'
import type { PuntoSerieCompleto } from '../datos/tipos'
import { Burbuja, FilaBurbuja, Rejilla } from './base'
import { marcas } from './CasosLluvia'
import { COLOR, useTamano } from './util'

const M = { arriba: 10, derecha: 10, abajo: 24, izquierda: 48 }

/** Color de cada año: el actual en blanco, el anterior en azul y los demás en gris. */
function colorAnio(anio: number, actual: number) {
  return anio === actual ? '#fff' : anio === actual - 1 ? COLOR.azul : COLOR.grisApagado
}

/**
 * Casos por semana epidemiológica, una línea por año: muestra en qué época sube cada enfermedad. Pasar por la leyenda
 * o por el gráfico resalta los años y una guía da el valor de cada uno en esa semana.
 */
export function Estacionalidad({ serie }: { serie: PuntoSerieCompleto[] }) {
  const caja = useRef<HTMLDivElement>(null)
  const { ancho, alto } = useTamano(caja)
  const reducido = useReducedMotion()
  const [semana, setSemana] = useState<number | null>(null)
  const [anioFoco, setAnioFoco] = useState<number | null>(null)

  const anios = useMemo(() => {
    const m = new Map<number, PuntoSerieCompleto[]>()
    for (const p of serie) m.set(p.anio, [...(m.get(p.anio) ?? []), p])
    return [...m].sort((a, b) => a[0] - b[0])
  }, [serie])
  const actual = anios.at(-1)?.[0] ?? 0
  const marcasY = marcas(Math.max(1, ...serie.map(p => p.casos)))
  const x = scaleLinear().domain([1, 53]).range([M.izquierda, ancho - M.derecha])
  const y = scaleLinear().domain([0, marcasY.at(-1) ?? 1]).range([alto - M.abajo, M.arriba])
  const trazo = line<PuntoSerieCompleto>().x(p => x(p.semana)).y(p => y(p.casos)).curve(curveMonotoneX)
  const mover = (e: PointerEvent) => {
    const r = caja.current?.getBoundingClientRect()
    if (r) setSemana(Math.max(1, Math.min(53, Math.round(x.invert(e.clientX - r.left)))))
  }
  const orden = [...anios].sort((a, b) => (a[0] === (anioFoco ?? actual) ? 1 : 0) - (b[0] === (anioFoco ?? actual) ? 1 : 0))

  return (
    <div className="flex h-full flex-col">
      <div className="mb-3 flex flex-wrap gap-1.5">
        {anios.map(([a]) => (
          <button key={a} type="button" onPointerEnter={() => setAnioFoco(a)} onPointerLeave={() => setAnioFoco(null)}
            className={`cifra flex items-center gap-1.5 rounded-full border px-2 py-0.5 text-[0.68rem] transition-colors ${anioFoco === a ? 'border-white/25 text-tinta' : 'border-white/[0.08] text-tinta-3'}`}>
            <span className="h-0.5 w-3 rounded-full" style={{ background: colorAnio(a, actual) }} />{a}
          </button>
        ))}
      </div>
      <div ref={caja} className="relative min-h-0 flex-1" onPointerMove={mover} onPointerLeave={() => setSemana(null)}>
        {ancho > 0 && (
          <svg width={ancho} height={alto} className="block" role="img" aria-label="Casos por semana epidemiológica de cada año">
            <Rejilla marcas={marcasY} y={y} x0={M.izquierda} x1={ancho - M.derecha} formato={v => numero(v)} />
            {[1, 10, 20, 30, 40, 52].map(s => (
              <text key={s} x={x(s)} y={alto - 6} textAnchor="middle" className="cifra fill-tinta-3 text-[11px]">S{s}</text>
            ))}
            {orden.map(([a, puntos], i) => {
              const foco = anioFoco == null ? a >= actual - 1 : anioFoco === a
              const color = colorAnio(a, actual)
              return (
                <motion.path key={a} d={trazo(puntos) ?? ''} fill="none" stroke={anioFoco === a && a < actual - 1 ? '#fff' : color}
                  strokeWidth={a === actual ? 2.2 : foco ? 1.8 : 1.1} strokeLinejoin="round"
                  style={a === actual ? { filter: 'drop-shadow(0 0 6px rgb(255 255 255 / 0.4))' } : undefined}
                  initial={reducido ? false : { pathLength: 0, opacity: 0 }}
                  animate={{ pathLength: 1, opacity: foco ? 1 : anioFoco != null ? 0.15 : 0.45 }}
                  transition={{ pathLength: { duration: 1.2, delay: i * 0.08 }, opacity: { duration: 0.2 } }} />
              )
            })}
            {semana != null && <line x1={x(semana)} x2={x(semana)} y1={M.arriba} y2={alto - M.abajo} stroke="rgb(255 255 255 / 0.25)" />}
          </svg>
        )}
        {semana != null && (
          <Burbuja x={x(semana)} y={4} ancho={ancho}>
            <p className="cifra text-[0.68rem] text-tinta-3">Semana {semana}</p>
            {[...anios].reverse().map(([a, puntos]) => {
              const p = puntos.find(q => q.semana === semana)
              return p ? <FilaBurbuja key={a} color={colorAnio(a, actual)} trazo="linea" nombre={String(a)} valor={numero(p.casos)} /> : null
            })}
          </Burbuja>
        )}
      </div>
    </div>
  )
}
