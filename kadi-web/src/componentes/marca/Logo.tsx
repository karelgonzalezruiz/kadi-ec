import { CAJA_ISOTIPO, CAJA_LOGO, TRAZOS_ISOTIPO, TRAZOS_LOGO } from './trazos'

interface Props {
  className?: string
  titulo?: string
}

/** Logo principal, plano, en el color del texto (currentColor). */
export function LogoPlano({ className, titulo = 'KADI' }: Props) {
  return (
    <svg viewBox={CAJA_LOGO} className={className} role="img" aria-label={titulo} fill="currentColor">
      {TRAZOS_LOGO.map(d => <path key={d} d={d} />)}
    </svg>
  )
}

/** Isotipo (la K), plano. */
export function IsotipoPlano({ className, titulo = 'KADI' }: Props) {
  return (
    <svg viewBox={CAJA_ISOTIPO} className={className} role="img" aria-label={titulo} fill="currentColor">
      {TRAZOS_ISOTIPO.map(d => <path key={d} d={d} />)}
    </svg>
  )
}
