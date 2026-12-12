import { useInView } from 'motion/react'
import { useMemo, useRef } from 'react'
import type { Nivel, ProvinciasGeo, RiesgoProvincia } from '../../datos/tipos'
import { type Punto, rasterizar } from './rasterizar'

/** Separación de la cuadrícula en grados: unos 2 500 puntos para el continente, 260 para Galápagos. */
const PASO = 0.09
const PASO_GALAPAGOS = 0.05
const GALAPAGOS = '20'

export const COLOR_NIVEL: Record<Nivel, string> = {
  alto: 'var(--color-riesgo-alto)',
  medio: 'var(--color-riesgo-medio)',
  bajo: 'var(--color-riesgo-bajo)',
}

interface Props {
  riesgo: RiesgoProvincia[]
  provincias: ProvinciasGeo
  resaltada: string | null
  alResaltar: (cod: string | null) => void
}

function agrupar(puntos: Punto[]) {
  const grupos = new Map<string, Punto[]>()
  for (const p of puntos) grupos.set(p.cod, [...(grupos.get(p.cod) ?? []), p])
  return [...grupos.entries()]
}

/** Puntos de una zona del mapa: un grupo por provincia, pintado con su nivel de riesgo. */
function Puntos({ puntos, paso, riesgo, encendido, resaltada, alResaltar }: Omit<Props, 'provincias' | 'riesgo'> & {
  puntos: Punto[]; paso: number; riesgo: Map<string, RiesgoProvincia>; encendido: boolean
}) {
  const ancho = Math.max(...puntos.map(p => p.x)) + paso / 2
  const alto = Math.max(...puntos.map(p => p.y)) + paso / 2
  return (
    <svg viewBox={`0 0 ${ancho} ${alto}`} className="block h-auto w-full overflow-visible" onPointerLeave={() => alResaltar(null)}>
      {agrupar(puntos).map(([cod, pts]) => {
        const r = riesgo.get(cod)
        const nivel = r?.nivel
        return (
          <g key={cod} onPointerEnter={() => alResaltar(cod)}
            style={{ opacity: resaltada && resaltada !== cod ? 0.32 : 1, transition: 'opacity 250ms' }}>
            <g className={encendido && nivel === 'alto' ? 'animate-[late-suave_2.6s_ease-in-out_infinite]' : undefined}
              style={{
                fill: encendido && nivel ? COLOR_NIVEL[nivel] : 'var(--color-sin-dato)',
                transition: 'fill 700ms cubic-bezier(0.22, 1, 0.36, 1)',
                transitionDelay: encendido ? `${(r?.ranking ?? 24) * 45}ms` : '0ms',
              }}>
              {pts.map(p => <circle key={`${p.x},${p.y}`} cx={p.x} cy={p.y} r={paso * 0.36} />)}
            </g>
          </g>
        )
      })}
    </svg>
  )
}

/** Ecuador en puntos: continente y, en un recuadro, Galápagos. Cada provincia se enciende con su nivel de riesgo. */
export function MapaPuntos({ riesgo, provincias, resaltada, alResaltar }: Props) {
  const ref = useRef<HTMLDivElement>(null)
  const encendido = useInView(ref, { once: true, amount: 0.35 })
  const continente = useMemo(() => rasterizar(provincias, { paso: PASO, excluir: [GALAPAGOS] }), [provincias])
  const islas = useMemo(() => rasterizar(provincias, { paso: PASO_GALAPAGOS, solo: [GALAPAGOS] }), [provincias])
  const porCodigo = useMemo(() => new Map(riesgo.map(r => [r.cod_provincia, r])), [riesgo])
  const comun = { riesgo: porCodigo, encendido, resaltada, alResaltar }

  return (
    <div ref={ref} className="relative">
      <div className="mx-auto w-[86%]">
        <Puntos puntos={continente} paso={PASO} {...comun} />
      </div>
      <figure className="absolute bottom-0 right-0 w-[28%] rounded-2xl border border-white/[0.08] bg-white/[0.03] p-3 backdrop-blur-md">
        <Puntos puntos={islas} paso={PASO_GALAPAGOS} {...comun} />
        <figcaption className="rotulo mt-2 text-[10.5px] text-texto-3 2xl:text-[12px]">Galápagos · a 1 000 km</figcaption>
      </figure>
    </div>
  )
}
