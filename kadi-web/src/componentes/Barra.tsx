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

const ITEM = 'relative flex h-8 items-center gap-1 rounded-full px-3.5 text-[14px] text-texto-2 transition-colors ' +
  'duration-200 hover:text-texto focus-visible:outline-2 focus-visible:outline-texto 2xl:h-10 2xl:px-4 2xl:text-[15px]'

function Resaltado() {
  return <motion.span layoutId="resaltado" transition={RESORTE} className="absolute inset-0 -z-10 rounded-full bg-white/[0.09]" />
}

/** Barra a lo ancho, estilo Autonomix: marca a la izquierda, índices al centro y el dashboard a la derecha.
 *  Arriba del todo es transparente; al bajar se vuelve cristal oscuro. */
export function Barra() {
  const activa = useSeccionActiva(INDICES.map(i => i.id))
  const [conFondo, setConFondo] = useState(false)
  const [menuMovil, setMenuMovil] = useState(false)
  const anterior = useRef(0)
  const { scrollY } = useScroll()

  useMotionValueEvent(scrollY, 'change', y => {
    setConFondo(y > 24)
    const direccion = direccionScroll(anterior.current, y)
    if (direccion === null) return
    anterior.current = y
    if (direccion === 'abajo') setMenuMovil(false)
  })

  const ir = (id: string) => { irA(id); setMenuMovil(false) }

  return (
    <header className="fixed inset-x-0 top-0 z-50">
      <div aria-hidden className={`absolute inset-0 -z-10 border-b transition-[background-color,border-color,backdrop-filter] duration-500 ${conFondo
        ? 'border-white/[0.07] bg-black/55 backdrop-blur-xl backdrop-saturate-150'
        : 'border-transparent bg-transparent'}`} />
      <Menu.Root delayDuration={80} aria-label="Secciones"
        className="relative mx-auto grid h-16 max-w-[max(1680px,80vw)] grid-cols-[1fr_auto_1fr] items-center px-[clamp(20px,5vw,96px)] 2xl:h-20">
        <a href="#inicio" aria-label="KADI, ir al inicio" onClick={e => { e.preventDefault(); ir('inicio') }}
          className="flex items-center gap-3 justify-self-start text-texto">
          <span className="grid size-9 place-items-center rounded-full border border-white/10 bg-white/[0.06] shadow-[inset_0_1px_0_rgb(255_255_255/0.1)] 2xl:size-10">
            <IsotipoPlano className="h-[13px] translate-x-[1.5px] 2xl:h-[15px]" />
          </span>
          <LogoPlano className="h-[13px] 2xl:h-[15px]" />
        </a>

        <LayoutGroup id="barra">
          <Menu.List className="isolate hidden items-center gap-0.5 rounded-full border border-white/[0.07] bg-white/[0.03] p-1 md:flex">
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

        <div className="flex items-center gap-1 justify-self-end">
          <Boton tamano="chico" href="/dashboard" flecha className="2xl:h-10 2xl:text-[14px] 2xl:[--c:32px]">Ver dashboard</Boton>
          <button type="button" aria-label={menuMovil ? 'Cerrar menú' : 'Abrir menú'} aria-expanded={menuMovil}
            onClick={() => setMenuMovil(m => !m)}
            className="grid size-9 place-items-center rounded-full text-texto md:hidden">
            <svg viewBox="0 0 16 10" className="w-4" aria-hidden>
              <path d={menuMovil ? 'M3 1l10 8M13 1L3 9' : 'M1 1h14M1 9h14'} stroke="currentColor" strokeWidth="1.4" strokeLinecap="round" />
            </svg>
          </button>
        </div>

        {/* Fuera de la lista, para que el menú de fases no se corte. */}
        <div className="absolute left-1/2 top-full -translate-x-1/2 pt-2">
          <Menu.Viewport />
        </div>

        <AnimatePresence>
          {menuMovil && (
            <motion.ul initial={{ opacity: 0, y: -6 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -6 }}
              transition={{ duration: 0.2 }}
              className="cristal-denso absolute inset-x-4 top-full mt-2 rounded-2xl p-2 md:hidden">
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
