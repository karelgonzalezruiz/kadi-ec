import { AnimatePresence, motion } from 'motion/react'
import { useState } from 'react'
import { Link } from 'react-router'
import { IsotipoPlano } from '../../componentes/marca/Logo'
import { useTablero } from '../estado'
import { SECCIONES } from '../secciones'
import { Icono } from './Icono'

const RESORTE = { type: 'spring', duration: 0.5, bounce: 0.12 } as const

function Etiqueta({ visible, children }: { visible: boolean; children: string }) {
  return (
    <AnimatePresence initial={false}>
      {visible && (
        <motion.span initial={{ opacity: 0, x: -4 }} animate={{ opacity: 1, x: 0 }} exit={{ opacity: 0, x: -4 }}
          transition={{ duration: 0.18 }} className="whitespace-nowrap text-[0.84rem]">
          {children}
        </motion.span>
      )}
    </AnimatePresence>
  )
}

function Punto({ color, texto, visible }: { color: string; texto: string; visible: boolean }) {
  return (
    <div className="flex h-7 items-center gap-3 px-[1.05rem]" title={texto}>
      <span className="relative grid size-2 place-items-center">
        <span className="size-2 rounded-full" style={{ background: color, boxShadow: `0 0 10px ${color}` }} />
      </span>
      <Etiqueta visible={visible}>{texto}</Etiqueta>
    </div>
  )
}

/**
 * Riel de navegación fijo a la izquierda, en el margen negro: la K vuelve a la landing, un icono por sección y
 * abajo el estado del sistema. Al pasar el mouse se despliega con los nombres. En pantallas angostas va abajo.
 */
export function Riel() {
  const { seccion, ir, riesgo, enVivo } = useTablero()
  const [abierto, setAbierto] = useState(false)

  const api = riesgo.error ? { color: 'var(--color-rojo)', texto: 'API sin respuesta' }
    : riesgo.datos ? { color: 'var(--color-verde)', texto: 'API conectada' } : { color: 'var(--color-tinta-3)', texto: 'Conectando…' }
  const vivo = enVivo.conectado ? { color: 'var(--color-verde)', texto: 'En vivo' } : { color: 'var(--color-tinta-3)', texto: 'En vivo: sin conexión' }

  return (
    <>
      <motion.nav aria-label="Secciones del dashboard"
        onMouseEnter={() => setAbierto(true)} onMouseLeave={() => setAbierto(false)}
        onFocus={() => setAbierto(true)} onBlur={e => { if (!e.currentTarget.contains(e.relatedTarget)) setAbierto(false) }}
        animate={{ width: abierto ? '12.5rem' : '3.6rem' }} transition={RESORTE}
        className="vidrio fixed top-1/2 z-40 hidden -translate-y-1/2 flex-col gap-1 overflow-hidden rounded-[1.6rem] py-2 lg:flex"
        style={{ left: 'max(0.75rem, calc(var(--margen) / 2 - 1.8rem))' }}>
        <Link to="/" aria-label="Volver al inicio de KADI"
          className="flex h-11 items-center gap-3 rounded-full px-[0.95rem] text-tinta">
          <span className="grid size-[1.7rem] shrink-0 place-items-center rounded-full border border-white/12 bg-white/[0.06]">
            <IsotipoPlano className="h-[0.62rem] translate-x-[1px]" />
          </span>
          <Etiqueta visible={abierto}>Volver al inicio</Etiqueta>
        </Link>
        <span className="mx-3 my-1 h-px bg-white/[0.08]" />

        <ul className="flex flex-col gap-1 px-1.5">
          {SECCIONES.map(s => {
            const activa = s.id === seccion.id
            return (
              <li key={s.id}>
                <button type="button" onClick={() => ir(s.id)} aria-current={activa ? 'page' : undefined} title={abierto ? undefined : s.nombre}
                  className={`relative flex h-11 w-full items-center gap-3 rounded-full px-[0.95rem] transition-colors duration-200 ${activa ? 'text-tinta' : 'text-tinta-3 hover:text-tinta'}`}>
                  {activa && <motion.span layoutId="riel-activa" transition={RESORTE}
                    className="absolute inset-0 -z-10 rounded-full bg-white/[0.1] shadow-[inset_0_1px_0_rgb(255_255_255/0.1)]" />}
                  <Icono d={s.icono} className="size-[1.15rem] shrink-0" />
                  <Etiqueta visible={abierto}>{s.nombre}</Etiqueta>
                </button>
              </li>
            )
          })}
        </ul>

        <span className="mx-3 my-1 h-px bg-white/[0.08]" />
        <Punto {...api} visible={abierto} />
        <Punto {...vivo} visible={abierto} />
      </motion.nav>

      {/* Teléfono y tableta: la misma navegación en una barra abajo */}
      <nav aria-label="Secciones del dashboard" className="vidrio fixed inset-x-3 bottom-3 z-40 flex justify-between rounded-full p-1.5 lg:hidden">
        {SECCIONES.map(s => (
          <button key={s.id} type="button" onClick={() => ir(s.id)} aria-label={s.nombre} aria-current={s.id === seccion.id ? 'page' : undefined}
            className={`grid h-10 flex-1 place-items-center rounded-full ${s.id === seccion.id ? 'bg-white/10 text-tinta' : 'text-tinta-3'}`}>
            <Icono d={s.icono} className="size-[1.1rem]" />
          </button>
        ))}
      </nav>
    </>
  )
}
