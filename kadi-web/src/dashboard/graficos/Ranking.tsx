import { motion } from 'motion/react'
import { useState } from 'react'
import { porcentaje } from '../../datos/formato'
import type { Nivel, RiesgoProvincia } from '../datos/tipos'
import { FiltroNivel } from '../componentes/Nivel'
import { COLOR_NIVEL } from './util'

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

  return (
    <div className="flex h-full min-h-0 flex-col">
      <FiltroNivel valor={filtro} alCambiar={setFiltro} todos="Todas" className="mb-3" />
      <ol className="-mr-2 flex min-h-0 flex-1 flex-col overflow-y-auto pr-2">
        {visibles.map((r, i) => {
          const activa = hover === r.cod_provincia || seleccion === r.cod_provincia
          return (
            <li key={r.cod_provincia}>
              <button type="button" onClick={() => alElegir(r.cod_provincia)}
                onPointerEnter={() => setHover(r.cod_provincia)} onPointerLeave={() => setHover(null)}
                className={`grid w-full grid-cols-[1fr_auto] items-center gap-x-2 rounded-[0.6rem] px-2 py-[0.42rem] text-left transition-colors duration-150 ${activa ? 'bg-white/[0.06]' : 'hover:bg-white/[0.03]'}`}>
                <span className={`truncate text-[0.8rem] ${activa ? 'text-tinta' : 'text-tinta-2'}`}>{r.provincia}</span>
                <span className="cifra text-[0.76rem] text-tinta">{porcentaje(r.probabilidad)}</span>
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
