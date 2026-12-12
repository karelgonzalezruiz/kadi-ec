import './tablero.css'
import { AnimatePresence, motion } from 'motion/react'
import { type ComponentType, useEffect, useRef } from 'react'
import { Cabecera } from './componentes/Cabecera'
import { Chat } from './componentes/Chat'
import { Estrellas } from './componentes/Estrellas'
import { Riel } from './componentes/Riel'
import { Esqueleto, Tarjeta, useLuzTarjetas } from './componentes/Tarjeta'
import { ProveedorTablero, useTablero } from './estado'
import type { IdSeccion } from './secciones'
import Panorama from './vistas/Panorama'
import Provincia from './vistas/Provincia'
import Escenarios from './vistas/Escenarios'
import Tendencias from './vistas/Tendencias'
import Modelo from './vistas/Modelo'

/** Mientras se construye una sección: la forma de sus bloques. */
function EnConstruccion() {
  return (
    <div className="grid grid-cols-12 gap-4">
      {[4, 4, 4, 7, 5].map((columnas, i) => (
        <div key={i} style={{ gridColumn: `span ${columnas}` }}>
          <Tarjeta className="h-full min-h-[14rem]" titulo={<Esqueleto className="h-4 w-32" />}>
            <Esqueleto className="mt-2 min-h-[8rem] w-full flex-1" />
          </Tarjeta>
        </div>
      ))}
    </div>
  )
}

const CONTENIDO: Record<IdSeccion, ComponentType> = {
  panorama: Panorama,
  provincia: Provincia,
  escenarios: Escenarios,
  tendencias: Tendencias,
  modelo: Modelo,
  alertas: EnConstruccion,
}

function Panel() {
  const { seccion } = useTablero()
  const panel = useRef<HTMLElement>(null)
  useLuzTarjetas(panel)
  const Contenido = CONTENIDO[seccion.id]

  // Al cambiar de sección, vuelve arriba del panel.
  useEffect(() => { window.scrollTo({ top: 0, behavior: 'instant' as ScrollBehavior }) }, [seccion.id])

  return (
    <main ref={panel} className="vidrio-panel relative mx-auto mb-24 mt-6 w-[var(--panel)] rounded-[1.75rem] lg:mb-10 2xl:mt-10">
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
    return () => { document.title = anterior }
  }, [])

  return (
    <ProveedorTablero>
      <div className="tablero relative isolate overflow-x-clip">
        <Estrellas />
        <Riel />
        <Panel />
        <Chat />
      </div>
    </ProveedorTablero>
  )
}
