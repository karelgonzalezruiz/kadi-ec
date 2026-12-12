import { motion, useReducedMotion } from 'motion/react'
import { useState } from 'react'

export interface EjeRadar { clave: string; nombre: string; detalle?: string }
export interface SerieRadar { clave: string; nombre: string; color: string; valores: number[]; detalles?: string[] }

const R = 100
const ANILLOS = [20, 40, 60, 80, 100]

/**
 * Radar de rendimiento (escala 0–100): la serie enfocada va al frente con puntos y relleno opcional, las demás
 * quedan como contorno. Al pasar el mouse por un vértice, abajo aparece su valor exacto.
 */
export function Radar({ ejes, series, enfocada, relleno }: { ejes: EjeRadar[]; series: SerieRadar[]; enfocada: string; relleno: boolean }) {
  const reducido = useReducedMotion()
  const [vertice, setVertice] = useState<{ serie: string; eje: number } | null>(null)
  const n = ejes.length
  const angulo = (i: number) => (Math.PI * 2 * i) / n - Math.PI / 2
  const punto = (i: number, v: number) => [Math.cos(angulo(i)) * (v / 100) * R, Math.sin(angulo(i)) * (v / 100) * R] as const
  const poligono = (valores: number[]) => valores.map((v, i) => punto(i, Math.max(0, Math.min(100, v))).join(',')).join(' ')
  const orden = [...series].sort((a, b) => (a.clave === enfocada ? 1 : 0) - (b.clave === enfocada ? 1 : 0))
  const activa = series.find(s => s.clave === (vertice?.serie ?? enfocada))
  const indiceEje = vertice?.eje ?? null

  return (
    <div className="flex flex-1 flex-col">
      <svg viewBox="-158 -138 316 270" className="mx-auto mt-2 w-full max-w-[25rem] flex-1 overflow-visible" role="img"
        aria-label={series.map(s => `${s.nombre}: ${ejes.map((e, i) => `${e.nombre} ${Math.round(s.valores[i])}`).join(', ')}`).join('. ')}>
        {ANILLOS.map(a => (
          <polygon key={a} points={poligono(ejes.map(() => a))} fill={a === 100 ? 'rgb(255 255 255 / 0.02)' : 'none'} stroke="rgb(255 255 255 / 0.08)" />
        ))}
        {ejes.map((e, i) => {
          const [x, y] = punto(i, 100)
          const [tx, ty] = punto(i, 122)
          return (
            <g key={e.clave}>
              <line x1={0} y1={0} x2={x} y2={y} stroke="rgb(255 255 255 / 0.08)" />
              <text x={tx} y={ty} dy="0.32em" textAnchor={Math.abs(tx) < 8 ? 'middle' : tx > 0 ? 'start' : 'end'}
                className={`text-[9.5px] transition-colors ${indiceEje === i ? 'fill-tinta' : 'fill-tinta-2'}`}>{e.nombre}</text>
            </g>
          )
        })}

        {orden.map(s => {
          const enFoco = s.clave === enfocada
          return (
            <g key={s.clave} pointerEvents={enFoco ? undefined : 'none'}>
              <motion.polygon points={poligono(s.valores)} fill={s.color} stroke={s.color} strokeLinejoin="round"
                initial={reducido ? false : { scale: 0, opacity: 0 }}
                animate={{ scale: 1, opacity: 1, fillOpacity: enFoco && relleno ? 0.22 : 0, strokeOpacity: enFoco ? 1 : 0.55, strokeWidth: enFoco ? 2 : 1.2 }}
                style={{ originX: '0px', originY: '0px', filter: enFoco ? `drop-shadow(0 0 8px ${s.color}66)` : undefined }}
                transition={{ duration: 0.7, ease: [0.22, 1, 0.36, 1] }} />
              {s.valores.map((v, i) => {
                const [x, y] = punto(i, Math.max(0, Math.min(100, v)))
                const activo = vertice?.serie === s.clave && vertice.eje === i
                return (
                  <g key={i} {...(enFoco ? { onPointerEnter: () => setVertice({ serie: s.clave, eje: i }), onPointerLeave: () => setVertice(null), className: 'cursor-pointer' } : { pointerEvents: 'none' })}>
                    {enFoco && <circle cx={x} cy={y} r={11} fill="transparent" />}
                    <motion.circle cx={x} cy={y} fill={enFoco ? s.color : '#000'} stroke={s.color} strokeWidth={1.5}
                      animate={{ r: activo ? 5.5 : enFoco ? 3.4 : 2.2 }} transition={{ duration: 0.15 }} />
                    {activo && <circle cx={x} cy={y} r={9} fill="none" stroke={s.color} strokeOpacity={0.5} strokeWidth={1.5} />}
                  </g>
                )
              })}
            </g>
          )
        })}
      </svg>
      <div className="mt-2 flex min-h-[2.2rem] items-center justify-between gap-3 border-t border-white/[0.06] pt-3 text-[0.78rem]">
        {activa && indiceEje != null ? (
          <p className="flex items-baseline gap-2 text-tinta-2">
            <span className="size-2 self-center rounded-full" style={{ background: activa.color }} />
            {activa.nombre} · {ejes[indiceEje].nombre}
            <span className="cifra text-[1rem] font-medium text-tinta">{Math.round(activa.valores[indiceEje])}</span>
            {(activa.detalles?.[indiceEje] ?? ejes[indiceEje].detalle) && <span className="text-tinta-3">{activa.detalles?.[indiceEje] ?? ejes[indiceEje].detalle}</span>}
          </p>
        ) : <p className="text-tinta-3">Pasa el mouse por un vértice para ver su valor.</p>}
      </div>
    </div>
  )
}
