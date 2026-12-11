import { useId } from 'react'
import { CAJA_ISOTIPO, idSvg, TRAZOS_ISOTIPO } from './trazos'

interface Props {
  className?: string
  /** Un brillo diagonal recorre la K cada pocos segundos. */
  destello?: boolean
}

/** La K cromada (variante B aprobada): degradado metálico, bisel especular y borde fino, sin halo. */
export function KMetalica({ className, destello = false }: Props) {
  const id = idSvg(useId())
  const trazos = TRAZOS_ISOTIPO.map(d => <path key={d} d={d} />)
  return (
    <svg viewBox={CAJA_ISOTIPO} className={className} role="img" aria-label="KADI">
      <defs>
        <linearGradient id={`${id}cromo`} gradientUnits="userSpaceOnUse" x1="0" y1="-40" x2="0" y2="100">
          <stop offset="0" stopColor="#FFFFFF" />
          <stop offset=".30" stopColor="#D9D6CF" />
          <stop offset=".47" stopColor="#7E7C77" />
          <stop offset=".50" stopColor="#3B3A37" />
          <stop offset=".56" stopColor="#B9B6AF" />
          <stop offset=".80" stopColor="#F2F0EB" />
          <stop offset="1" stopColor="#8E8C86" />
        </linearGradient>
        <linearGradient id={`${id}brillo`} gradientUnits="userSpaceOnUse" x1="-20" y1="-60" x2="200" y2="120">
          <stop offset=".35" stopColor="#fff" stopOpacity="0" />
          <stop offset=".45" stopColor="#fff" stopOpacity=".55" />
          <stop offset=".52" stopColor="#fff" stopOpacity="0" />
        </linearGradient>
        <linearGradient id={`${id}borde`} gradientUnits="userSpaceOnUse" x1="0" y1="-40" x2="0" y2="100">
          <stop offset="0" stopColor="#fff" stopOpacity=".9" />
          <stop offset=".5" stopColor="#fff" stopOpacity=".1" />
          <stop offset="1" stopColor="#fff" stopOpacity=".35" />
        </linearGradient>
        <filter id={`${id}bisel`} x="-10%" y="-10%" width="120%" height="120%">
          <feGaussianBlur in="SourceAlpha" stdDeviation="2.2" result="b" />
          <feSpecularLighting in="b" surfaceScale="4" specularConstant="1.1" specularExponent="28" lightingColor="#ffffff" result="s">
            <feDistantLight azimuth="235" elevation="38" />
          </feSpecularLighting>
          <feComposite in="s" in2="SourceAlpha" operator="in" result="s2" />
          <feComposite in="SourceGraphic" in2="s2" operator="arithmetic" k1="0" k2="1" k3=".55" k4="0" />
        </filter>
        <clipPath id={`${id}k`}>{trazos}</clipPath>
      </defs>
      <g fill={`url(#${id}cromo)`} filter={`url(#${id}bisel)`}>{trazos}</g>
      <g clipPath={`url(#${id}k)`}>
        <rect x="-150" y="-140" width="580" height="326" fill={`url(#${id}brillo)`}
          className={destello ? 'animate-[destello_6s_var(--ease-salida)_infinite]' : undefined} />
      </g>
      <g fill="none" stroke={`url(#${id}borde)`} strokeWidth=".8" strokeLinejoin="round">{trazos}</g>
    </svg>
  )
}
