import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { irA } from './desplazamiento'

interface Props {
  children: ReactNode
  /** principal: píldora blanca; cristal: píldora translúcida */
  variante?: 'principal' | 'cristal'
  tamano?: 'normal' | 'chico'
  /** "/ruta" (app), "#seccion" (misma página) o URL externa */
  href?: string
  onClick?: () => void
  /** Flecha en un círculo a la derecha que, al pasar el mouse, sigue de largo y vuelve a entrar por la izquierda */
  flecha?: boolean
  className?: string
}

const BASE = 'group font-medium tracking-[-0.01em] inline-flex select-none items-center justify-center gap-2 rounded-full whitespace-nowrap ' +
  'transition-[background-color,border-color,color,transform] duration-200 ease-out active:scale-[0.98] ' +
  'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-texto'

const VARIANTES = {
  principal: 'bg-white text-black hover:bg-white/90',
  cristal: 'cristal text-texto hover:bg-white/10 hover:border-white/25',
}

const TAMANOS = {
  normal: 'h-12 px-6 text-[15px] 2xl:h-14 2xl:px-7 2xl:text-[16px]',
  chico: 'h-9 px-4 text-[13px]',
}

// Con flecha: --c es el diámetro del círculo, --i su separación del borde y --d lo que se corre el texto.
// --fuera lleva un círculo justo afuera del botón, que lo recorta (overflow-hidden).
const CON_FLECHA = {
  normal: '[--c:38px] [--i:5px] [--d:35px] h-12 pl-[22px] pr-[calc(var(--c)+var(--i)+14px)] text-[15px] ' +
    '2xl:[--c:44px] 2xl:[--i:6px] 2xl:[--d:42px] 2xl:h-14 2xl:pl-[26px] 2xl:text-[16px]',
  chico: '[--c:28px] [--i:4px] [--d:26px] h-9 pl-4 pr-[calc(var(--c)+var(--i)+10px)] text-[13px] ' +
    '2xl:[--c:34px] 2xl:[--i:5px] 2xl:[--d:31px] 2xl:h-11 2xl:pl-5 2xl:text-[15px]',
}

const CIRCULO = {
  principal: 'bg-black text-white',
  cristal: 'bg-texto text-fondo',
}

const SUAVE = 'duration-500 ease-[cubic-bezier(0.65,0,0.35,1)]'

function Circulo({ variante, lado }: { variante: keyof typeof CIRCULO; lado: 'derecha' | 'izquierda' }) {
  // Derecha: en reposo a la vista; al pasar el mouse sigue de largo y sale por el borde derecho.
  // Izquierda: en reposo afuera, tras el borde izquierdo; al pasar el mouse entra. Al soltar, todo vuelve al revés.
  const movimiento = lado === 'derecha'
    ? 'right-[var(--i)] translate-x-0 group-hover:translate-x-[var(--fuera)]'
    : 'left-[var(--i)] -translate-x-[var(--fuera)] group-hover:translate-x-0'
  return (
    <span aria-hidden
      className={`absolute top-[var(--i)] grid size-[var(--c)] place-items-center rounded-full transition-transform ${SUAVE} ${movimiento} ${CIRCULO[variante]}`}>
      <svg viewBox="0 0 16 16" className="w-[42%]" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round">
        <path d="M2.5 8h11M9 3.5 13.5 8 9 12.5" />
      </svg>
    </span>
  )
}

export function Boton({ children, variante = 'principal', tamano = 'normal', href, onClick, flecha = false, className = '' }: Props) {
  const clases = `${BASE} ${VARIANTES[variante]} ${flecha ? `relative overflow-hidden [--fuera:calc(var(--c)+var(--i)*2+2px)] ${CON_FLECHA[tamano]}` : TAMANOS[tamano]} ${className}`
  const contenido = flecha ? (
    <>
      <span className={`block transition-transform ${SUAVE} group-hover:translate-x-[var(--d)]`}>{children}</span>
      <Circulo variante={variante} lado="derecha" />
      <Circulo variante={variante} lado="izquierda" />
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
