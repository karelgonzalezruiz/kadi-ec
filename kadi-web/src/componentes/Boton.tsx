import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { irA } from './desplazamiento'

interface Props {
  children: ReactNode
  /** principal: píldora blanca; cristal: píldora translúcida; contorno: transparente con borde blanco (la barra) */
  variante?: 'principal' | 'cristal' | 'contorno'
  tamano?: 'normal' | 'chico'
  /** "/ruta" (app), "#seccion" (misma página) o URL externa */
  href?: string
  onClick?: () => void
  /** Flecha en un círculo a la derecha que, al pasar el mouse, se desliza a la izquierda */
  flecha?: boolean
  className?: string
}

const BASE = 'group font-medium tracking-[-0.01em] inline-flex select-none items-center justify-center gap-2 rounded-full whitespace-nowrap ' +
  'transition-[background-color,border-color,color,transform] duration-200 ease-out active:scale-[0.98] ' +
  'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-texto'

const VARIANTES = {
  principal: 'bg-white text-black hover:bg-white/90',
  cristal: 'cristal text-texto hover:bg-white/10 hover:border-white/25',
  contorno: 'border border-white/80 text-white hover:bg-white/10',
}

const TAMANOS = {
  normal: 'h-12 px-6 text-[15px] 2xl:h-14 2xl:px-7 2xl:text-[16px]',
  chico: 'h-9 px-4 text-[13px]',
}

// Con flecha: --c es el diámetro del círculo y --i su separación del borde. El texto deja a la derecha
// el lugar del círculo y, al pasar el mouse, se corre lo mismo que el círculo para quedar centrado al otro lado.
const CON_FLECHA = {
  normal: '[--c:38px] [--i:5px] [--d:35px] h-12 pl-[22px] pr-[calc(var(--c)+var(--i)+14px)] text-[15px] ' +
    '2xl:[--c:44px] 2xl:[--i:6px] 2xl:[--d:42px] 2xl:h-14 2xl:pl-[26px] 2xl:text-[16px]',
  chico: '[--c:28px] [--i:4px] [--d:26px] h-9 pl-4 pr-[calc(var(--c)+var(--i)+10px)] text-[13px]',
}

const CIRCULO = {
  principal: 'bg-black text-white',
  cristal: 'bg-texto text-fondo',
  contorno: 'bg-white text-black',
}

const SUAVE = 'duration-500 ease-[cubic-bezier(0.65,0,0.35,1)]'

export function Boton({ children, variante = 'principal', tamano = 'normal', href, onClick, flecha = false, className = '' }: Props) {
  const clases = `${BASE} ${VARIANTES[variante]} ${flecha ? `relative ${CON_FLECHA[tamano]}` : TAMANOS[tamano]} ${className}`
  const contenido = flecha ? (
    <>
      <span className={`block transition-transform ${SUAVE} group-hover:translate-x-[var(--d)]`}>{children}</span>
      <span aria-hidden
        className={`absolute top-[var(--i)] left-[calc(100%-var(--c)-var(--i))] grid size-[var(--c)] place-items-center rounded-full ` +
          `transition-[left] ${SUAVE} group-hover:left-[var(--i)] ${CIRCULO[variante]}`}>
        <svg viewBox="0 0 16 16" className="w-[42%]" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round">
          <path d="M2.5 8h11M9 3.5 13.5 8 9 12.5" />
        </svg>
      </span>
    </>
  ) : <span>{children}</span>
  if (href?.startsWith('/')) return <Link to={href} className={clases} onClick={onClick}>{contenido}</Link>
  if (href?.startsWith('#')) {
    return (
      <a href={href} className={clases} onClick={e => { e.preventDefault(); irA(href.slice(1)); onClick?.() }}>
        {contenido}
      </a>
    )
  }
  if (href) return <a href={href} target="_blank" rel="noreferrer" className={clases} onClick={onClick}>{contenido}</a>
  return <button type="button" className={clases} onClick={onClick}>{contenido}</button>
}
