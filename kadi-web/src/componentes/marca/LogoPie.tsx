import { useId } from 'react'
import { idSvg, TRAZOS_LOGO } from './trazos'

/** Las letras KADI gigantes del pie (sin la figura): relleno blanco que se desvanece hacia abajo. */
export function LogoPie({ className }: { className?: string }) {
  const id = idSvg(useId())
  return (
    <svg viewBox="184 -2 398 104" className={className} role="img" aria-label="KADI">
      <defs>
        <linearGradient id={id} x1="0" y1="0" x2="0" y2="100" gradientUnits="userSpaceOnUse">
          <stop offset="0" stopColor="#FFFFFF" stopOpacity=".9" />
          <stop offset=".6" stopColor="#FFFFFF" stopOpacity=".3" />
          <stop offset="1" stopColor="#FFFFFF" stopOpacity="0" />
        </linearGradient>
      </defs>
      <g fill={`url(#${id})`}>{TRAZOS_LOGO.slice(3).map(d => <path key={d} d={d} />)}</g>
    </svg>
  )
}
