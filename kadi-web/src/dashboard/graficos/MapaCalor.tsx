import { motion } from 'motion/react'
import { useRef, useState } from 'react'
import { numero } from '../../datos/formato'
import type { PuntoSerieCompleto } from '../datos/tipos'
import { COLOR } from './util'

export interface FilaCalor { cod: string; nombre: string; puntos: PuntoSerieCompleto[] }

/** Una semana es brote con la misma regla de KADI: más casos que el umbral endémico y al menos 2. */
const enBrote = (p: PuntoSerieCompleto) => p.brote === 1 || (p.casos > p.umbral && p.casos >= 2)

/**
 * Provincias por semanas: rojo si la semana estuvo en brote; si no, gris más claro cuanto más cerca del umbral.
 * Al pasar el mouse se ven las cifras de la celda y se resaltan su fila y su columna.
 */
export function MapaCalor({ filas, alElegir }: { filas: FilaCalor[]; alElegir: (cod: string) => void }) {
  const caja = useRef<HTMLDivElement>(null)
  const [celda, setCelda] = useState<{ f: number; c: number; x: number; y: number; ancho: number } | null>(null)
  const columnas = filas[0]?.puntos ?? []
  const punto = celda ? filas[celda.f]?.puntos[celda.c] : null

  return (
    <div ref={caja} className="relative" onPointerLeave={() => setCelda(null)}>
      <div className="grid items-center gap-x-3 gap-y-[3px]" style={{ gridTemplateColumns: `minmax(8rem, 11rem) repeat(${columnas.length}, minmax(0, 1fr))` }}>
        <span />
        {columnas.map((p, c) => (
          <span key={c} className={`cifra text-center text-[0.68rem] ${celda?.c === c ? 'text-tinta' : 'text-tinta-3'}`}>
            {c % 4 === 0 || c === columnas.length - 1 ? `S${p.semana}` : ''}
          </span>
        ))}
        {filas.map((fila, f) => (
          <div key={fila.cod} className="contents">
            <button type="button" onClick={() => alElegir(fila.cod)}
              className={`truncate text-left text-[0.74rem] transition-colors hover:text-tinta ${celda?.f === f ? 'text-tinta' : 'text-tinta-2'}`}>
              {fila.nombre}
            </button>
            {fila.puntos.map((p, c) => {
              const brote = enBrote(p)
              const razon = Math.min(1, p.casos / Math.max(1, p.umbral))
              return (
                <motion.span key={c} className="block aspect-[1.6] min-h-3 cursor-pointer rounded-[3px]"
                  style={{
                    background: brote ? COLOR.rojo : `rgb(255 255 255 / ${(0.04 + razon * 0.42).toFixed(3)})`,
                    outline: celda?.f === f && celda.c === c ? '1.5px solid #fff' : 'none', outlineOffset: 1,
                  }}
                  initial={{ opacity: 0 }} animate={{ opacity: celda && celda.f !== f && celda.c !== c ? 0.45 : 1 }}
                  transition={{ duration: 0.3, delay: celda ? 0 : (c + f) * 0.006 }}
                  onPointerEnter={e => {
                    const r = caja.current?.getBoundingClientRect()
                    const t = e.currentTarget.getBoundingClientRect()
                    if (r) setCelda({ f, c, x: t.left - r.left + t.width / 2, y: t.top - r.top, ancho: r.width })
                  }} />
              )
            })}
          </div>
        ))}
      </div>
      {celda && punto && (
        <div className="vidrio-denso pointer-events-none absolute z-20 w-max -translate-x-1/2 -translate-y-full rounded-[0.7rem] px-3 py-2 text-[0.72rem]"
          style={{ left: Math.min(Math.max(celda.x, 90), celda.ancho - 90), top: celda.y - 8 }}>
          <p className="font-medium text-tinta">{filas[celda.f].nombre}</p>
          <p className="cifra text-[0.66rem] text-tinta-3">Semana {punto.semana} · {punto.anio}</p>
          <p className="mt-1 text-tinta-2"><span className="cifra text-tinta">{numero(punto.casos)}</span> casos · umbral <span className="cifra">{numero(punto.umbral)}</span></p>
          {enBrote(punto) && <p className="mt-0.5 text-rojo">En brote</p>}
        </div>
      )}
    </div>
  )
}
