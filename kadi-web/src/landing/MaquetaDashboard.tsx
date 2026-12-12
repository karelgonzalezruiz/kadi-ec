import { useEffect, useRef, useState } from 'react'

/** Tamaño real con el que se dibuja el dashboard dentro de la maqueta, antes de escalarlo al contenedor. */
const ANCHO = 1380
const ALTO = 1060

/**
 * Maqueta del hero: el dashboard de verdad (sección Provincia, con el riel abierto) dentro de un iframe quieto,
 * escalado al ancho del contenedor. Muestra los datos de la semana sin repetir código del dashboard.
 */
export function MaquetaDashboard() {
  const caja = useRef<HTMLDivElement>(null)
  const [escala, setEscala] = useState(0)
  const [lista, setLista] = useState(false)

  useEffect(() => {
    const el = caja.current
    if (!el) return
    const medir = () => setEscala(el.clientWidth / ANCHO)
    medir()
    const ro = new ResizeObserver(medir)
    ro.observe(el)
    return () => ro.disconnect()
  }, [])

  return (
    <div ref={caja} className="relative w-full overflow-hidden" style={{ height: ALTO * escala }}
      aria-label="Vista previa del dashboard de KADI" role="img">
      {escala > 0 && (
        <iframe src="/dashboard/provincia?maqueta" title="Vista previa del dashboard" tabIndex={-1} aria-hidden loading="eager" scrolling="no"
          onLoad={() => setTimeout(() => setLista(true), 400)}
          className="pointer-events-none absolute left-0 top-0 origin-top-left border-0 bg-transparent transition-opacity duration-700"
          style={{ width: ANCHO, height: ALTO, transform: `scale(${escala})`, opacity: lista ? 1 : 0, colorScheme: 'dark' }} />
      )}
      {/* El dashboard sigue hacia abajo: se funde con el fondo */}
      <div aria-hidden className="pointer-events-none absolute inset-x-0 bottom-0 h-[22%] bg-gradient-to-t from-black to-transparent" />
    </div>
  )
}
