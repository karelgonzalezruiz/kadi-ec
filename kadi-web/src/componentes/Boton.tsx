import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { irA } from './desplazamiento'

interface Props {
  children: ReactNode
  /** principal: píldora marfil; cristal: píldora translúcida */
  variante?: 'principal' | 'cristal'
  tamano?: 'normal' | 'chico'
  /** "/ruta" (app), "#seccion" (misma página) o URL externa */
  href?: string
  onClick?: () => void
  /** Flecha al final que se adelanta al pasar el mouse */
  flecha?: '→' | '›' | null
  className?: string
}

const BASE = 'group rotulo inline-flex select-none items-center justify-center gap-2 rounded-full whitespace-nowrap ' +
  'transition-[background-color,border-color,color,transform] duration-200 ease-out active:scale-[0.98] ' +
  'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-texto'

const VARIANTES = {
  principal: 'bg-boton text-fondo hover:bg-texto',
  cristal: 'cristal text-texto hover:bg-white/10 hover:border-white/25',
}

const TAMANOS = {
  normal: 'h-12 px-6 text-[13px] 2xl:h-14 2xl:px-7 2xl:text-[14px]',
  chico: 'h-9 px-4 text-[11.5px]',
}

export function Boton({ children, variante = 'principal', tamano = 'normal', href, onClick, flecha = null, className = '' }: Props) {
  const clases = `${BASE} ${VARIANTES[variante]} ${TAMANOS[tamano]} ${className}`
  const contenido = (
    <>
      <span>{children}</span>
      {flecha && (
        <span aria-hidden className="transition-transform duration-200 ease-out group-hover:translate-x-[3px]">{flecha}</span>
      )}
    </>
  )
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
