import { AnimatePresence, motion } from 'motion/react'
import { useEffect, useRef, useState } from 'react'
import { porcentaje } from '../../datos/formato'
import { useTablero } from '../estado'
import { COLOR_NIVEL } from '../graficos/util'

interface Props {
  /** Sin valor ni alCambiar, maneja la provincia de todo el tablero */
  valor?: string | null
  alCambiar?: (cod: string) => void
  excluir?: string[]
  /** Color de la serie que representa (comparaciones) */
  color?: string
  tamano?: 'normal' | 'chico'
  /** Abre la lista hacia arriba (para selectores al pie de una tarjeta) */
  arriba?: boolean
  etiqueta?: string
  /** Ocupa todo el ancho que le dan; el nombre se recorta si no cabe */
  lleno?: boolean
}

/** Botón con la provincia elegida que abre una lista con buscador (las 24, por riesgo). */
export function SelectorProvincia({ valor, alCambiar, excluir = [], color, tamano = 'normal', arriba = false, etiqueta = 'Provincia', lleno = false }: Props = {}) {
  const tablero = useTablero()
  const { riesgo } = tablero
  const provincia = alCambiar ? valor ?? null : tablero.provincia
  const elegirProvincia = alCambiar ?? tablero.elegirProvincia
  const [abierto, setAbierto] = useState(false)
  const [filtro, setFiltro] = useState('')
  // En pantallas angostas la lista se alinea por la derecha si por la izquierda no cabe
  const [aLaDerecha, setALaDerecha] = useState(false)
  const caja = useRef<HTMLDivElement>(null)
  const datos = [...(riesgo.datos ?? [])].filter(r => !excluir.includes(r.cod_provincia)).sort((a, b) => a.ranking - b.ranking)
  const actual = datos.find(r => r.cod_provincia === provincia)
  const normal = (s: string) => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
  const visibles = datos.filter(r => normal(r.provincia).includes(normal(filtro)))

  useEffect(() => {
    if (!abierto) return
    const fuera = (e: PointerEvent) => { if (!caja.current?.contains(e.target as Node)) setAbierto(false) }
    const tecla = (e: KeyboardEvent) => { if (e.key === 'Escape') { e.stopPropagation(); setAbierto(false) } }
    addEventListener('pointerdown', fuera)
    addEventListener('keydown', tecla, true)
    return () => { removeEventListener('pointerdown', fuera); removeEventListener('keydown', tecla, true) }
  }, [abierto])

  const alternar = () => {
    const rem = parseFloat(getComputedStyle(document.documentElement).fontSize)
    setALaDerecha((caja.current?.getBoundingClientRect().left ?? 0) + 19 * rem > document.documentElement.clientWidth - 8)
    setAbierto(a => !a)
  }
  const elegir = (cod: string) => { elegirProvincia(cod); setAbierto(false); setFiltro('') }

  return (
    <div ref={caja} className={`relative ${lleno ? 'min-w-0 flex-1' : ''}`}>
      <button type="button" onClick={alternar} aria-expanded={abierto} aria-haspopup="listbox" aria-label={`${etiqueta}: ${actual?.provincia ?? 'sin elegir'}`}
        className={`flex items-center rounded-full border ${lleno ? 'w-full' : ''} border-white/[0.1] bg-white/[0.04] transition-colors hover:border-white/20 ${tamano === 'chico' ? 'h-8 gap-2 pl-3 pr-2.5 text-[0.76rem]' : 'h-10 gap-3 pl-4 pr-3 text-[0.88rem]'}`}>
        {color ? <span className="h-0.5 w-3.5 shrink-0 rounded-full" style={{ background: color }} />
          : actual && <span className="size-2 rounded-full" style={{ background: COLOR_NIVEL[actual.nivel] }} />}
        <span className={`truncate font-medium ${lleno ? 'min-w-0 flex-1 text-left' : 'max-w-[11rem]'}`}>{actual?.provincia ?? 'Elegir provincia'}</span>
        {actual && <span className="cifra text-tinta-3">{porcentaje(actual.probabilidad)}</span>}
        <svg viewBox="0 0 16 16" className={`size-3.5 shrink-0 text-tinta-3 transition-transform ${abierto ? 'rotate-180' : ''}`} fill="none" stroke="currentColor" strokeWidth={1.6} aria-hidden>
          <path d="M4 6l4 4 4-4" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
      </button>
      <AnimatePresence>
        {abierto && (
          <motion.div initial={{ opacity: 0, y: arriba ? 6 : -6, scale: 0.98 }} animate={{ opacity: 1, y: 0, scale: 1 }} exit={{ opacity: 0, y: arriba ? 6 : -6, scale: 0.98 }}
            transition={{ duration: 0.16 }} style={{ originY: arriba ? 1 : 0 }}
            className={`panel-solido absolute ${aLaDerecha ? 'right-0' : 'left-0'} z-40 w-[19rem] overflow-hidden rounded-[1rem] ${arriba ? `bottom-full mb-2` : tamano === 'chico' ? 'top-10' : 'top-12'}`}>
            <input autoFocus value={filtro} onChange={e => setFiltro(e.target.value)} placeholder="Buscar provincia…" aria-label="Buscar provincia"
              onKeyDown={e => { if (e.key === 'Enter' && visibles[0]) elegir(visibles[0].cod_provincia) }}
              className="w-full border-b border-white/[0.08] bg-transparent px-4 py-3 text-[0.84rem] outline-none placeholder:text-tinta-3" />
            <ul role="listbox" className="max-h-[20rem] overflow-y-auto p-1.5">
              {visibles.map(r => (
                <li key={r.cod_provincia} role="option" aria-selected={r.cod_provincia === provincia}>
                  <button type="button" onClick={() => elegir(r.cod_provincia)}
                    className={`flex w-full items-center gap-3 rounded-[0.6rem] px-3 py-2 text-left text-[0.82rem] transition-colors ${r.cod_provincia === provincia ? 'bg-white/[0.08] text-tinta' : 'text-tinta-2 hover:bg-white/[0.04] hover:text-tinta'}`}>
                    <span className="size-1.5 rounded-full" style={{ background: COLOR_NIVEL[r.nivel] }} />
                    <span className="flex-1 truncate">{r.provincia}</span>
                    <span className="cifra text-tinta-3">{porcentaje(r.probabilidad)}</span>
                  </button>
                </li>
              ))}
              {visibles.length === 0 && <li className="px-3 py-3 text-[0.8rem] text-tinta-3">Ninguna provincia con ese nombre.</li>}
            </ul>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  )
}
