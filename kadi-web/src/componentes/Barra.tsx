import * as Menu from '@radix-ui/react-navigation-menu'
import { AnimatePresence, motion, useMotionValueEvent, useScroll } from 'motion/react'
import { useRef, useState } from 'react'
import { FASES } from '../landing/contenidoFases'
import { Boton } from './Boton'
import { irA } from './desplazamiento'
import { direccionScroll } from './direccionScroll'
import { LogoPlano } from './marca/Logo'
import { useSeccionActiva } from './useSeccionActiva'

export const INDICES = [
  { id: 'que-hace', texto: 'Qué hace' },
  { id: 'datos', texto: 'Datos' },
  { id: 'fases', texto: 'Fases' },
  { id: 'resultados', texto: 'Resultados' },
  { id: 'blog', texto: 'Blog' },
]

const ENLACE = 'flex h-10 items-center gap-1.5 text-[15px] transition-colors duration-200 hover:text-white ' +
  'focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-white 2xl:text-[16.5px]'

const ANCHO = 'mx-auto max-w-[max(1680px,80vw)] px-[clamp(20px,5vw,96px)]'

/** Barra a lo ancho, estilo Autonomix: el logo a la izquierda y, a la derecha, los índices y el dashboard.
 *  No tiene fondo: se funde con «difference», así el logo, los índices y el botón se invierten solos
 *  sobre lo que pasa por debajo. Los menús desplegables viven fuera de esa capa para no invertirse. */
export function Barra() {
  const activa = useSeccionActiva(INDICES.map(i => i.id))
  const [menuMovil, setMenuMovil] = useState(false)
  const anterior = useRef(0)
  const { scrollY } = useScroll()

  useMotionValueEvent(scrollY, 'change', y => {
    const direccion = direccionScroll(anterior.current, y)
    if (direccion === null) return
    anterior.current = y
    if (direccion === 'abajo') setMenuMovil(false)
  })

  const ir = (id: string) => { irA(id); setMenuMovil(false) }
  const tono = (id: string) => activa === id ? 'text-white' : 'text-white/60'

  return (
    <Menu.Root delayDuration={80} aria-label="Secciones">
      {/* Velo: lo que sube por debajo se apaga antes de cruzarse con el logo y los índices. */}
      <div aria-hidden className="pointer-events-none fixed inset-x-0 top-0 z-40 h-28 bg-[linear-gradient(to_bottom,#000_0%,rgb(0_0_0/0.85)_45%,transparent_100%)] 2xl:h-32" />
      <header className="pointer-events-none fixed inset-x-0 top-0 z-50 text-white mix-blend-difference">
        <div className={`${ANCHO} flex h-20 items-center justify-between 2xl:h-24`}>
          <a href="#inicio" aria-label="KADI, ir al inicio" onClick={e => { e.preventDefault(); ir('inicio') }}
            className="pointer-events-auto">
            <LogoPlano className="h-[19px] 2xl:h-[23px]" />
          </a>

          <div className="pointer-events-auto flex items-center gap-[clamp(20px,2.4vw,44px)]">
            <Menu.List className="hidden items-center gap-[clamp(20px,2.2vw,40px)] md:flex">
              {INDICES.map(({ id, texto }) => id === 'fases' ? (
                <Menu.Item key={id}>
                  <Menu.Trigger className={`${ENLACE} ${tono(id)} group data-[state=open]:text-white`}
                    onClick={e => { if (e.detail > 0) ir(id) }}>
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
                  <Menu.Link href={`#${id}`} className={`${ENLACE} ${tono(id)}`} aria-current={activa === id ? 'location' : undefined}
                    onClick={e => { e.preventDefault(); ir(id) }}>
                    {texto}
                  </Menu.Link>
                </Menu.Item>
              ))}
            </Menu.List>

            <Boton variante="contorno" tamano="chico" href="/dashboard" flecha className="2xl:h-11 2xl:text-[15px] 2xl:[--c:35px]">
              Ver dashboard
            </Boton>
            <button type="button" aria-label={menuMovil ? 'Cerrar menú' : 'Abrir menú'} aria-expanded={menuMovil}
              onClick={() => setMenuMovil(m => !m)}
              className="-mr-2 grid size-10 place-items-center md:hidden">
              <svg viewBox="0 0 16 10" className="w-4" aria-hidden>
                <path d={menuMovil ? 'M3 1l10 8M13 1L3 9' : 'M1 1h14M1 9h14'} stroke="currentColor" strokeWidth="1.4" strokeLinecap="round" />
              </svg>
            </button>
          </div>
        </div>
      </header>

      {/* Fuera de la capa que se invierte: el menú de Fases y el menú del teléfono. */}
      <div className="fixed inset-x-0 top-20 z-50 2xl:top-24">
        <div className={`${ANCHO} relative flex justify-end`}>
          <div className="absolute right-[clamp(150px,14vw,300px)] top-0">
            <Menu.Viewport />
          </div>
        </div>
        <AnimatePresence>
          {menuMovil && (
            <motion.ul initial={{ opacity: 0, y: -6 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -6 }}
              transition={{ duration: 0.2 }}
              className="cristal-denso absolute inset-x-4 top-0 rounded-2xl p-2 md:hidden">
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
      </div>
    </Menu.Root>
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
