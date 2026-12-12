import { useId } from 'react'
import { CAJA_ISOTIPO, CAJA_LOGO, idSvg, TRAZOS_ISOTIPO, TRAZOS_LOGO } from './trazos'

interface Props {
  className?: string
  titulo?: string
}

/** Logo completo, plano, en el color del texto (currentColor). */
export function LogoPlano({ className, titulo = 'KADI' }: Props) {
  return (
    <svg viewBox={CAJA_LOGO} className={className} role="img" aria-label={titulo} fill="currentColor">
      {TRAZOS_LOGO.map(d => <path key={d} d={d} />)}
    </svg>
  )
}

/** Isotipo (la K tumbada), plano. */
export function IsotipoPlano({ className, titulo = 'KADI' }: Props) {
  return (
    <svg viewBox={CAJA_ISOTIPO} className={className} role="img" aria-label={titulo} fill="currentColor">
      {TRAZOS_ISOTIPO.map(d => <path key={d} d={d} />)}
    </svg>
  )
}

/** Isotipo con brillo metálico: blanco arriba a la izquierda, gris abajo a la derecha. */
export function IsotipoMetal({ className, titulo = 'KADI' }: Props) {
  const id = idSvg(useId())
  return (
    <svg viewBox={CAJA_ISOTIPO} className={className} role="img" aria-label={titulo}>
      <defs>
        <linearGradient id={id} x1="0" y1="0" x2="120" y2="80" gradientUnits="userSpaceOnUse">
          <stop offset="0" stopColor="#FFFFFF" />
          <stop offset=".5" stopColor="#DADADA" />
          <stop offset="1" stopColor="#6E6E6E" />
        </linearGradient>
      </defs>
      <g fill={`url(#${id})`}>{TRAZOS_ISOTIPO.map(d => <path key={d} d={d} />)}</g>
    </svg>
  )
}
