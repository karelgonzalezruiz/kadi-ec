import { AnimatePresence, motion } from 'motion/react'
import { useEffect, useId, useRef, type ReactNode } from 'react'
import { detenerScroll } from './desplazamiento'

const SALIDA = [0.22, 1, 0.36, 1] as const

interface Props {
  abierta: boolean
  alCerrar: () => void
  titulo: string
  children: ReactNode
}

/** Ventana de cristal sobre la página difuminada. Se cierra con la X, con Escape o con un clic afuera. */
export function Ventana({ abierta, ...resto }: Props) {
  return <AnimatePresence>{abierta && <Contenido {...resto} />}</AnimatePresence>
}

function Contenido({ alCerrar, titulo, children }: Omit<Props, 'abierta'>) {
  const dialogo = useRef<HTMLDialogElement>(null)
  const idTitulo = useId()

  // <dialog> modal: el navegador encierra el foco y deja quieto lo de atrás; al cerrar, el foco vuelve al botón.
  useEffect(() => {
    const d = dialogo.current
    const anterior = document.activeElement
    d?.showModal()
    const soltar = detenerScroll()
    return () => {
      soltar()
      d?.close()
      if (anterior instanceof HTMLElement) anterior.focus({ preventScroll: true })
    }
  }, [])

  return (
    <motion.dialog ref={dialogo} aria-labelledby={idTitulo} data-lenis-prevent
      onCancel={e => { e.preventDefault(); alCerrar() }}
      className="fixed inset-0 m-0 size-full max-h-none max-w-none overflow-y-auto overscroll-contain bg-transparent text-texto backdrop:bg-transparent">
      <motion.div aria-hidden className="fixed inset-0 bg-black/45 backdrop-blur-xl"
        initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }} transition={{ duration: 0.3 }} />
      <div className="relative grid min-h-full place-items-center p-4 sm:p-8" onClick={e => { if (e.target === e.currentTarget) alCerrar() }}>
        <motion.div className="cristal-liquido relative w-full max-w-[min(76rem,88vw)] rounded-[1.75rem] p-6 max-sm:max-w-none sm:p-9 2xl:max-w-[min(96rem,80vw)] 2xl:p-12"
          initial={{ opacity: 0, y: 24, scale: 0.97 }} animate={{ opacity: 1, y: 0, scale: 1 }} exit={{ opacity: 0, y: 12, scale: 0.98, transition: { duration: 0.2 } }}
          transition={{ duration: 0.5, ease: SALIDA }}>
          <div className="flex items-start justify-between gap-6">
            <h2 id={idTitulo} className="titular text-[clamp(28px,2.5vw,64px)]">{titulo}</h2>
            <button type="button" onClick={alCerrar} aria-label="Cerrar"
              className="-mr-1 -mt-1 grid size-10 shrink-0 place-items-center rounded-full border border-white/10 bg-white/[0.06] text-texto-2 transition-colors hover:bg-white/[0.12] hover:text-texto focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-white">
              <svg viewBox="0 0 16 16" className="size-4" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" aria-hidden>
                <path d="M4 4l8 8M12 4l-8 8" />
              </svg>
            </button>
          </div>
          {children}
        </motion.div>
      </div>
    </motion.dialog>
  )
}
