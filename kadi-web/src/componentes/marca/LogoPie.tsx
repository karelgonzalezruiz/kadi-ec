import { useId } from 'react'
import { idSvg, TRAZOS_LOGO } from './trazos'

/** Logo gigante del pie (variante C): relleno marfil que se desvanece hacia abajo y halo difuminado que respira. */
export function LogoPie({ className }: { className?: string }) {
  const id = idSvg(useId())
  const trazos = TRAZOS_LOGO.map(d => <path key={d} d={d} />)
  return (
    <svg viewBox="-30 -80 710 190" className={className} role="img" aria-label="KADI">
      <defs>
        <linearGradient id={`${id}relleno`} x1="0" y1="-60" x2="0" y2="110" gradientUnits="userSpaceOnUse">
          <stop offset="0" stopColor="#F5F3EE" stopOpacity=".95" />
          <stop offset=".55" stopColor="#F5F3EE" stopOpacity=".35" />
          <stop offset="1" stopColor="#F5F3EE" stopOpacity="0" />
        </linearGradient>
        <filter id={`${id}halo`} x="-20%" y="-60%" width="140%" height="220%">
          <feGaussianBlur stdDeviation="16" />
        </filter>
      </defs>
      <g fill="#F5F3EE" filter={`url(#${id}halo)`} className="animate-[respira_6s_ease-in-out_infinite]" opacity=".22">
        {trazos}
      </g>
      <g fill={`url(#${id}relleno)`}>{trazos}</g>
    </svg>
  )
}
