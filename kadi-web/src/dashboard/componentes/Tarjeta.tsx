import { type ReactNode, type RefObject, useEffect } from 'react'

interface Props {
  titulo?: ReactNode
  subtitulo?: ReactNode
  /** Controles a la derecha del título */
  accion?: ReactNode
  className?: string
  children?: ReactNode
}

/** Caja de cristal con sombra; el borde se enciende cuando el cursor pasa cerca (ver useLuzTarjetas). */
export function Tarjeta({ titulo, subtitulo, accion, className = '', children }: Props) {
  return (
    <section className={`tarjeta flex flex-col p-5 2xl:p-6 ${className}`}>
      {(titulo || accion) && (
        <header className="mb-4 flex items-start justify-between gap-4">
          <div className="min-w-0">
            {titulo && <h3 className="text-[0.95rem] font-medium tracking-[-0.01em] text-tinta">{titulo}</h3>}
            {subtitulo && <p className="mt-0.5 text-[0.78rem] text-tinta-3">{subtitulo}</p>}
          </div>
          {accion && <div className="shrink-0">{accion}</div>}
        </header>
      )}
      {children}
    </section>
  )
}

const ALCANCE = 220

/**
 * Enciende el borde de las tarjetas cercanas al cursor (como Magic Bento): una sola escucha en el contenedor
 * y un cuadro de animación por movimiento.
 */
export function useLuzTarjetas(contenedor: RefObject<HTMLElement | null>) {
  useEffect(() => {
    const raiz = contenedor.current
    if (!raiz || matchMedia('(prefers-reduced-motion: reduce)').matches) return
    let cuadro = 0
    let x = 0, y = 0
    const pintar = () => {
      cuadro = 0
      for (const t of raiz.querySelectorAll<HTMLElement>('.tarjeta')) {
        const r = t.getBoundingClientRect()
        const dx = Math.max(r.left - x, 0, x - r.right)
        const dy = Math.max(r.top - y, 0, y - r.bottom)
        const distancia = Math.hypot(dx, dy)
        t.style.setProperty('--x', `${x - r.left}px`)
        t.style.setProperty('--y', `${y - r.top}px`)
        t.style.setProperty('--luz', distancia > ALCANCE ? '0' : (1 - distancia / ALCANCE).toFixed(2))
      }
    }
    const mover = (e: PointerEvent) => {
      x = e.clientX; y = e.clientY
      if (!cuadro) cuadro = requestAnimationFrame(pintar)
    }
    const salir = () => {
      for (const t of raiz.querySelectorAll<HTMLElement>('.tarjeta')) t.style.setProperty('--luz', '0')
    }
    raiz.addEventListener('pointermove', mover)
    raiz.addEventListener('pointerleave', salir)
    return () => {
      cancelAnimationFrame(cuadro)
      raiz.removeEventListener('pointermove', mover)
      raiz.removeEventListener('pointerleave', salir)
    }
  }, [contenedor])
}

/** Bloque gris que brilla mientras llegan los datos. */
export function Esqueleto({ className = '' }: { className?: string }) {
  return <div aria-hidden className={`esqueleto ${className}`} />
}

/** La API no respondió: el motivo y un botón para intentar otra vez. */
export function ErrorCarga({ error, reintentar }: { error: Error; reintentar: () => void }) {
  return (
    <div role="alert" className="flex flex-col items-start gap-3 py-6 text-[0.85rem] text-tinta-2">
      <p><span className="text-tinta">No se pudo cargar.</span> {error.message}</p>
      <button type="button" onClick={reintentar}
        className="cifra rounded-full border border-white/12 px-3.5 py-1.5 text-[0.75rem] text-tinta transition-colors hover:bg-white/8">
        Reintentar
      </button>
    </div>
  )
}
