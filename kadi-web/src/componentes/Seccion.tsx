import type { ReactNode } from 'react'

interface Props {
  id: string
  children: ReactNode
  className?: string
}

/** Sección de la landing con el ancho de lectura común. */
export function Seccion({ id, children, className = '' }: Props) {
  return (
    <section id={id} className={`relative scroll-mt-24 px-[clamp(20px,5vw,96px)] py-[clamp(64px,5.5vw,128px)] ${className}`}>
      <div className="mx-auto max-w-[max(1680px,80vw)]">
        {children}
      </div>
    </section>
  )
}
