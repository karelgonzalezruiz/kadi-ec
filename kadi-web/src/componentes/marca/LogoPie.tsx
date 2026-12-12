import { useId } from 'react'
import { idSvg, TRAZOS_LOGO } from './trazos'

/** Logo gigante del pie: relleno blanco que se desvanece hacia abajo. */
export function LogoPie({ className }: { className?: string }) {
  const id = idSvg(useId())
  return (
    <svg viewBox="0 -2 582 104" className={className} role="img" aria-label="KADI">
      <defs>
        <linearGradient id={id} x1="0" y1="0" x2="0" y2="100" gradientUnits="userSpaceOnUse">
          <stop offset="0" stopColor="#FFFFFF" stopOpacity=".9" />
          <stop offset=".6" stopColor="#FFFFFF" stopOpacity=".3" />
          <stop offset="1" stopColor="#FFFFFF" stopOpacity="0" />
        </linearGradient>
      </defs>
      <g fill={`url(#${id})`}>{TRAZOS_LOGO.map(d => <path key={d} d={d} />)}</g>
    </svg>
  )
}
