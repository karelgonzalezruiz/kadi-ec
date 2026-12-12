import { motion } from 'motion/react'
import { useState } from 'react'
import { porcentaje } from '../../datos/formato'
import type { Nivel, RiesgoProvincia } from '../datos/tipos'
import { COLOR_NIVEL, NIVELES, NOMBRE_NIVEL } from './util'

interface Props {
  riesgo: RiesgoProvincia[]
  hover: string | null
  setHover: (cod: string | null) => void
  seleccion: string | null
  alElegir: (cod: string) => void
}

/** Las 24 provincias de mayor a menor riesgo, con barras y filtros por nivel; se sincroniza con el mapa. */
export function Ranking({ riesgo, hover, setHover, seleccion, alElegir }: Props) {
  const [filtro, setFiltro] = useState<Nivel | null>(null)
  const ordenadas = [...riesgo].sort((a, b) => a.ranking - b.ranking)
  const visibles = filtro ? ordenadas.filter(r => r.nivel === filtro) : ordenadas
  const conteo = (n: Nivel) => riesgo.filter(r => r.nivel === n).length

  return (
    <div className="flex h-full min-h-0 flex-col">
      <div className="mb-3 flex flex-wrap gap-1.5" role="group" aria-label="Filtrar por nivel">
        <Chip activo={!filtro} onClick={() => setFiltro(null)} texto="Todas" n={riesgo.length} />
        {NIVELES.map(n => (
          <Chip key={n} activo={filtro === n} onClick={() => setFiltro(filtro === n ? null : n)} texto={NOMBRE_NIVEL[n]} n={conteo(n)} color={COLOR_NIVEL[n]} />
        ))}
      </div>
      <ol className="-mr-2 flex min-h-0 flex-1 flex-col overflow-y-auto pr-2">
        {visibles.map((r, i) => {
          const activa = hover === r.cod_provincia || seleccion === r.cod_provincia
          return (
            <li key={r.cod_provincia}>
              <button type="button" onClick={() => alElegir(r.cod_provincia)}
                onPointerEnter={() => setHover(r.cod_provincia)} onPointerLeave={() => setHover(null)}
                className={`grid w-full grid-cols-[1.6rem_1fr_auto] items-center gap-x-2 rounded-[0.6rem] px-2 py-[0.42rem] text-left transition-colors duration-150 ${activa ? 'bg-white/[0.06]' : 'hover:bg-white/[0.03]'}`}>
                <span className="mono text-[0.68rem] text-tinta-3">{String(r.ranking).padStart(2, '0')}</span>
                <span className={`truncate text-[0.8rem] ${activa ? 'text-tinta' : 'text-tinta-2'}`}>{r.provincia}</span>
                <span className="cifra text-[0.76rem] text-tinta">{porcentaje(r.probabilidad)}</span>
                <span />
                <span className="col-span-2 mt-1.5 h-[3px] overflow-hidden rounded-full bg-white/[0.06]">
                  <motion.span className="block h-full rounded-full" style={{ background: COLOR_NIVEL[r.nivel], originX: 0 }}
                    initial={{ scaleX: 0 }} animate={{ scaleX: Math.max(0.015, r.probabilidad) }}
                    transition={{ duration: 0.7, delay: Math.min(i, 12) * 0.03, ease: [0.22, 1, 0.36, 1] }} />
                </span>
              </button>
            </li>
          )
        })}
      </ol>
    </div>
  )
}

function Chip({ activo, onClick, texto, n, color }: { activo: boolean; onClick: () => void; texto: string; n: number; color?: string }) {
  return (
    <button type="button" onClick={onClick} aria-pressed={activo}
      className={`flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-[0.72rem] transition-colors ${activo ? 'border-white/25 bg-white/[0.08] text-tinta' : 'border-white/[0.08] text-tinta-3 hover:text-tinta'}`}>
      {color && <span className="size-1.5 rounded-full" style={{ background: color }} />}
      {texto}
      <span className="mono text-tinta-3">{n}</span>
    </button>
  )
}
