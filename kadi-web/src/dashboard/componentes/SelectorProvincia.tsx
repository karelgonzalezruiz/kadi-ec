import { AnimatePresence, motion } from 'motion/react'
import { useEffect, useRef, useState } from 'react'
import { porcentaje } from '../../datos/formato'
import { useTablero } from '../estado'
import { COLOR_NIVEL } from '../graficos/util'

/** Botón con la provincia elegida que abre una lista con buscador (las 24, por riesgo). */
export function SelectorProvincia() {
  const { riesgo, provincia, elegirProvincia } = useTablero()
  const [abierto, setAbierto] = useState(false)
  const [filtro, setFiltro] = useState('')
  const caja = useRef<HTMLDivElement>(null)
  const datos = [...(riesgo.datos ?? [])].sort((a, b) => a.ranking - b.ranking)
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

  const elegir = (cod: string) => { elegirProvincia(cod); setAbierto(false); setFiltro('') }

  return (
    <div ref={caja} className="relative">
      <button type="button" onClick={() => setAbierto(a => !a)} aria-expanded={abierto} aria-haspopup="listbox"
        className="flex h-10 items-center gap-3 rounded-full border border-white/[0.1] bg-white/[0.04] pl-4 pr-3 text-[0.88rem] transition-colors hover:border-white/20">
        {actual && <span className="size-2 rounded-full" style={{ background: COLOR_NIVEL[actual.nivel] }} />}
        <span className="font-medium">{actual?.provincia ?? 'Elegir provincia'}</span>
        {actual && <span className="cifra text-tinta-3">{porcentaje(actual.probabilidad)}</span>}
        <svg viewBox="0 0 16 16" className={`size-3.5 text-tinta-3 transition-transform ${abierto ? 'rotate-180' : ''}`} fill="none" stroke="currentColor" strokeWidth={1.6} aria-hidden>
          <path d="M4 6l4 4 4-4" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
      </button>
      <AnimatePresence>
        {abierto && (
          <motion.div initial={{ opacity: 0, y: -6, scale: 0.98 }} animate={{ opacity: 1, y: 0, scale: 1 }} exit={{ opacity: 0, y: -6, scale: 0.98 }}
            transition={{ duration: 0.16 }} style={{ originY: 0 }}
            className="vidrio-denso absolute left-0 top-12 z-40 w-[19rem] overflow-hidden rounded-[1rem]">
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
