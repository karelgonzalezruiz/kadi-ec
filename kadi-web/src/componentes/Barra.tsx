import * as Menu from '@radix-ui/react-navigation-menu'
import { AnimatePresence, LayoutGroup, motion, useMotionValueEvent, useScroll } from 'motion/react'
import { useRef, useState } from 'react'
import { FASES } from '../landing/contenidoFases'
import { Boton } from './Boton'
import { irA } from './desplazamiento'
import { direccionScroll } from './direccionScroll'
import { IsotipoPlano, LogoPlano } from './marca/Logo'
import { useSeccionActiva } from './useSeccionActiva'

export const INDICES = [
  { id: 'que-hace', texto: 'Qué hace' },
  { id: 'datos', texto: 'Datos' },
  { id: 'fases', texto: 'Fases' },
  { id: 'resultados', texto: 'Resultados' },
  { id: 'blog', texto: 'Blog' },
]

const RESORTE = { type: 'spring', duration: 0.55, bounce: 0.18 } as const

const ITEM = 'relative flex h-9 items-center gap-1 rounded-full px-3.5 text-[14px] text-texto-2 transition-colors ' +
  'duration-200 hover:text-texto focus-visible:outline-2 focus-visible:outline-texto 2xl:h-10 2xl:px-4 2xl:text-[15px]'

function Resaltado() {
  return <motion.span layoutId="resaltado" transition={RESORTE} className="absolute inset-0 -z-10 rounded-full bg-white/[0.09]" />
}

/** Barra flotante de cristal: índices de la landing, menú de fases y acceso al dashboard. Se repliega al bajar. */
export function Barra() {
  const activa = useSeccionActiva(INDICES.map(i => i.id))
  const [replegada, setReplegada] = useState(false)
  const [menuMovil, setMenuMovil] = useState(false)
  // Replegada se abre de nuevo mientras el mouse está encima, como la barra de Saro.
  const [encima, setEncima] = useState(false)
  const abierta = !replegada || encima
  const anterior = useRef(0)
  const cabecera = useRef<HTMLElement>(null)
  const { scrollY } = useScroll()

  useMotionValueEvent(scrollY, 'change', y => {
    const direccion = direccionScroll(anterior.current, y)
    if (direccion === null) return
    anterior.current = y
    // Con el foco del teclado dentro de la barra no se repliega: se perdería el elemento enfocado.
    const conFoco = cabecera.current?.contains(document.activeElement) ?? false
    setReplegada(direccion === 'abajo' && y > 160 && !conFoco)
    if (direccion === 'abajo') setMenuMovil(false)
  })

  const ir = (id: string) => { irA(id); setMenuMovil(false) }

  return (
    <header ref={cabecera} className="pointer-events-none fixed inset-x-0 top-4 z-50 flex justify-center px-4 2xl:top-6">
      <Menu.Root delayDuration={80} aria-label="Secciones" className="relative">
        <motion.div layout transition={RESORTE}
          onMouseEnter={() => setEncima(true)} onMouseLeave={() => setEncima(false)}
          className="pointer-events-auto relative isolate flex items-center gap-1 rounded-full p-1.5" style={{ borderRadius: 9999 }}>
          {/* El cristal va en una capa aparte para que el menú desplegable desenfoque la página y no la barra. */}
          <motion.span layout transition={RESORTE} aria-hidden className="cristal absolute inset-0 -z-10" style={{ borderRadius: 9999 }} />

          <motion.a layout="position" transition={RESORTE} href="#inicio" aria-label="KADI, ir al inicio"
            onClick={e => { e.preventDefault(); ir('inicio') }}
            className="grid size-9 shrink-0 place-items-center rounded-full border border-white/10 bg-[#1A1A18] text-texto shadow-[inset_0_1px_0_rgb(255_255_255/0.08)] 2xl:size-10">
            <IsotipoPlano className="h-[13px] translate-x-[1.5px] 2xl:h-[15px]" />
          </motion.a>

          {/* Replegada (y siempre en el teléfono): el nombre junto a la K, como Saro */}
          <AnimatePresence initial={false}>
            {!abierta && (
              <motion.span key="marca" className="hidden overflow-hidden md:block"
                initial={{ opacity: 0, width: 0 }} animate={{ opacity: 1, width: 'auto' }} exit={{ opacity: 0, width: 0 }}
                transition={RESORTE}>
                <LogoPlano className="mx-3 h-[13px] text-texto 2xl:h-[15px]" />
              </motion.span>
            )}
          </AnimatePresence>
          <LogoPlano className="mx-3 h-[13px] text-texto md:hidden" />

          <AnimatePresence initial={false}>
            {abierta && (
              <motion.div key="indices" className="hidden overflow-hidden md:block"
                initial={{ opacity: 0, width: 0 }} animate={{ opacity: 1, width: 'auto' }} exit={{ opacity: 0, width: 0 }}
                transition={RESORTE}>
                  <LayoutGroup id="barra">
                    <Menu.List className="isolate flex items-center gap-0.5 px-1">
                      {INDICES.map(({ id, texto }) => id === 'fases' ? (
                        <Menu.Item key={id}>
                          <Menu.Trigger className={`${ITEM} ${activa === id ? 'text-texto' : ''} group data-[state=open]:text-texto`}
                            onClick={e => { if (e.detail > 0) ir(id) }}>
                            {activa === id && <Resaltado />}
                            {texto}
                            <svg viewBox="0 0 10 6" aria-hidden className="mt-px h-[6px] w-[10px] transition-transform duration-200 group-data-[state=open]:rotate-180">
                              <path d="M1 1l4 4 4-4" fill="none" stroke="currentColor" strokeWidth="1.4" strokeLinecap="round" />
                            </svg>
                          </Menu.Trigger>
                          <Menu.Content className="w-[440px] 2xl:w-[500px]">
                            <MenuFases alElegir={n => ir(`fase-${n}`)} />
                          </Menu.Content>
                        </Menu.Item>
                      ) : (
                        <Menu.Item key={id}>
                          <Menu.Link href={`#${id}`} className={`${ITEM} ${activa === id ? 'text-texto' : ''}`}
                            onClick={e => { e.preventDefault(); ir(id) }}>
                            {activa === id && <Resaltado />}
                            {texto}
                          </Menu.Link>
                        </Menu.Item>
                      ))}
                    </Menu.List>
                  </LayoutGroup>
              </motion.div>
            )}
          </AnimatePresence>

          <motion.div layout="position" transition={RESORTE} className="flex items-center gap-1">
            <Boton tamano="chico" href="/dashboard" flecha className="2xl:h-10 2xl:text-[12.5px] 2xl:[--c:32px]">Ver dashboard</Boton>
            <button type="button" aria-label={menuMovil ? 'Cerrar menú' : 'Abrir menú'} aria-expanded={menuMovil}
              onClick={() => setMenuMovil(m => !m)}
              className="grid size-9 place-items-center rounded-full text-texto md:hidden">
              <svg viewBox="0 0 16 10" className="w-4" aria-hidden>
                <path d={menuMovil ? 'M3 1l10 8M13 1L3 9' : 'M1 1h14M1 9h14'} stroke="currentColor" strokeWidth="1.4" strokeLinecap="round" />
              </svg>
            </button>
          </motion.div>
        </motion.div>

        {/* Fuera del contenedor que recorta los índices, para que el menú de fases no se corte. */}
        <div className="pointer-events-auto absolute left-1/2 top-full -translate-x-1/2 pt-3">
          <Menu.Viewport />
        </div>

        <AnimatePresence>
          {menuMovil && (
            <motion.ul initial={{ opacity: 0, y: -6 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -6 }}
              transition={{ duration: 0.2 }}
              className="cristal-denso pointer-events-auto absolute inset-x-0 top-full mt-2 rounded-2xl p-2 md:hidden">
              {INDICES.map(({ id, texto }) => (
                <li key={id}>
                  <a href={`#${id}`} onClick={e => { e.preventDefault(); ir(id) }}
                    className="flex h-11 items-center rounded-xl px-4 text-[15px] text-texto-2 hover:bg-white/5 hover:text-texto">
                    {texto}
                  </a>
                </li>
              ))}
            </motion.ul>
          )}
        </AnimatePresence>
      </Menu.Root>
    </header>
  )
}

function MenuFases({ alElegir }: { alElegir: (numero: string) => void }) {
  return (
    <div className="cristal-denso animate-[aparece_180ms_var(--ease-salida)] rounded-2xl p-2">
      <p className="rotulo px-3 pb-1 pt-2 text-[11px] text-texto-3">Cómo funciona, de la gaceta a la alerta</p>
      <ul>
        {FASES.map(f => (
          <li key={f.numero}>
            <Menu.Link href={`#fase-${f.numero}`} onClick={e => { e.preventDefault(); alElegir(f.numero) }}
              className="group flex items-start gap-4 rounded-xl px-3 py-2.5 transition-colors duration-150 hover:bg-white/[0.07]">
              <span className="rotulo mt-[3px] text-[11px] text-texto-3 group-hover:text-texto-2">{f.numero}</span>
              <span>
                <span className="block text-[14.5px] text-texto 2xl:text-[15.5px]">{f.nombre}</span>
                <span className="block text-[13px] leading-snug text-texto-2 2xl:text-[14px]">{f.linea}</span>
              </span>
            </Menu.Link>
          </li>
        ))}
      </ul>
    </div>
  )
}
