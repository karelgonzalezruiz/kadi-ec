import { AnimatePresence, motion, useReducedMotion } from 'motion/react'
import { useEffect, useState } from 'react'
import { LogoPlano } from '../componentes/marca/Logo'

const CLAVE = 'kadi-carga'
const DURACION_MS = 1150

/** ¿Hay que mostrar la pantalla de carga? Solo la primera vez en la sesión y sin movimiento reducido. */
export function debeMostrarCarga(): boolean {
  if (typeof window === 'undefined') return false
  if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) return false
  return sessionStorage.getItem(CLAVE) === null
}

/** El logo blanco aparece de izquierda a derecha y se desvanece; como máximo 1,2 s. */
export function Carga({ alTerminar }: { alTerminar: () => void }) {
  const [visible, setVisible] = useState(true)
  const reducido = useReducedMotion()

  useEffect(() => {
    sessionStorage.setItem(CLAVE, '1')
    const t = setTimeout(() => setVisible(false), reducido ? 0 : DURACION_MS)
    return () => clearTimeout(t)
  }, [reducido])

  return (
    <AnimatePresence onExitComplete={alTerminar}>
      {visible && (
        <motion.div key="carga" aria-hidden className="fixed inset-0 z-[100] grid place-items-center bg-fondo"
          exit={{ opacity: 0 }} transition={{ duration: 0.45, ease: [0.22, 1, 0.36, 1] }}>
          <motion.div exit={{ scale: 1.04, opacity: 0 }} transition={{ duration: 0.45 }}>
            <LogoPlano className="barrido w-[min(56vw,720px)] text-texto" />
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  )
}
