import { useId } from 'react'
import { CAJA_LOGO, idSvg, TRAZOS_LOGO } from './trazos'

/**
 * Logo como matriz de puntos metálicos (variante D), para la pantalla de carga.
 * Con `encendido` los puntos aparecen de izquierda a derecha (máscara CSS que barre el dibujo).
 */
export function LogoPuntos({ className, encendido = true }: { className?: string; encendido?: boolean }) {
  const id = idSvg(useId())
  return (
    <svg viewBox={CAJA_LOGO} className={`${encendido ? 'barrido' : ''} ${className ?? ''}`} role="img" aria-label="KADI">
      <defs>
        <pattern id={`${id}p`} width="7" height="7" patternUnits="userSpaceOnUse">
          <circle cx="3.5" cy="3.5" r="2.3" fill="#fff" />
        </pattern>
        <linearGradient id={`${id}metal`} gradientUnits="userSpaceOnUse" x1="0" y1="-50" x2="0" y2="100">
          <stop offset="0" stopColor="#FFFFFF" />
          <stop offset=".45" stopColor="#CFCCC5" />
          <stop offset=".5" stopColor="#6E6C67" />
          <stop offset=".58" stopColor="#C4C1BA" />
          <stop offset="1" stopColor="#8E8C86" />
        </linearGradient>
        <mask id={`${id}m`} maskUnits="userSpaceOnUse" x="-10" y="-70" width="680" height="180">
          <rect x="-10" y="-70" width="680" height="180" fill={`url(#${id}p)`} />
        </mask>
      </defs>
      <g fill={`url(#${id}metal)`} mask={`url(#${id}m)`}>
        {TRAZOS_LOGO.map(d => <path key={d} d={d} />)}
      </g>
    </svg>
  )
}
