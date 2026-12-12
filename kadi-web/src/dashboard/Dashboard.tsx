import './tablero.css'
import { AnimatePresence, motion } from 'motion/react'
import { type ComponentType, useEffect, useRef } from 'react'
import { Cabecera } from './componentes/Cabecera'
import { Chat } from './componentes/Chat'
import { Riel } from './componentes/Riel'
import { useLuzTarjetas } from './componentes/Tarjeta'
import { ProveedorTablero, useTablero } from './estado'
import type { IdSeccion } from './secciones'
import Panorama from './vistas/Panorama'
import Provincia from './vistas/Provincia'
import Escenarios from './vistas/Escenarios'
import Tendencias from './vistas/Tendencias'
import Modelo from './vistas/Modelo'
import Alertas from './vistas/Alertas'

const CONTENIDO: Record<IdSeccion, ComponentType> = {
  panorama: Panorama,
  provincia: Provincia,
  escenarios: Escenarios,
  tendencias: Tendencias,
  modelo: Modelo,
  alertas: Alertas,
}

/** Con ?maqueta el dashboard se muestra quieto dentro del hero de la landing: riel abierto, sin chat ni estrellas. */
const MAQUETA = typeof location !== 'undefined' && new URLSearchParams(location.search).has('maqueta')

// Dentro del iframe inclinado del hero el navegador no detecta bien qué está a la vista (transformación 3D del padre):
// en la maqueta todo cuenta como visible, para que los gráficos que se animan al aparecer se dibujen completos.
if (MAQUETA) {
  class SiempreVisible {
    private alVer: IntersectionObserverCallback
    constructor(alVer: IntersectionObserverCallback) { this.alVer = alVer }
    observe(el: Element) {
      const r = el.getBoundingClientRect()
      queueMicrotask(() => this.alVer([{ isIntersecting: true, intersectionRatio: 1, target: el, boundingClientRect: r,
        intersectionRect: r, rootBounds: null, time: performance.now() }], this as unknown as IntersectionObserver))
    }
    unobserve() {}
    disconnect() {}
    takeRecords() { return [] }
  }
  window.IntersectionObserver = SiempreVisible as unknown as typeof IntersectionObserver
}

function Panel() {
  const { seccion } = useTablero()
  const panel = useRef<HTMLElement>(null)
  useLuzTarjetas(panel)
  const Contenido = CONTENIDO[seccion.id]

  // Al cambiar de sección, vuelve arriba del panel.
  useEffect(() => { window.scrollTo({ top: 0, behavior: 'instant' as ScrollBehavior }) }, [seccion.id])

  return (
    <main ref={panel} className={`vidrio-panel relative mb-24 mt-6 w-[var(--panel)] rounded-[1.75rem] lg:mb-10 ${MAQUETA ? 'ml-[14.5rem]' : 'mx-auto 2xl:mt-10'}`}>
      <Cabecera />
      <AnimatePresence mode="wait" initial={false}>
        <motion.div key={seccion.id} className="px-7 pb-8 pt-6 2xl:px-9 2xl:pb-10"
          initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -6 }}
          transition={{ duration: 0.28, ease: [0.22, 1, 0.36, 1] }}>
          <Contenido />
        </motion.div>
      </AnimatePresence>
    </main>
  )
}

export default function Dashboard() {
  useEffect(() => {
    const anterior = document.title
    document.title = 'Dashboard · KADI'
    if (MAQUETA) {
      // Dentro del iframe del hero: sin fondo y sin barra de desplazamiento.
      document.documentElement.style.background = 'transparent'
      document.documentElement.style.overflow = 'hidden'
      document.body.style.background = 'transparent'
      document.body.style.overflow = 'hidden'
    }
    return () => { document.title = anterior }
  }, [])

  return (
    <ProveedorTablero>
      <div className="tablero relative isolate overflow-x-clip" style={MAQUETA ? { '--panel': '1150px', background: 'transparent' } as React.CSSProperties : undefined}>
        <Riel fijo={MAQUETA} />
        <Panel />
        {!MAQUETA && <Chat />}
      </div>
    </ProveedorTablero>
  )
}
