import type { ReactNode } from 'react'

interface Props {
  id: string
  /** "01 · QUÉ HACE" */
  rotulo: string
  children: ReactNode
  className?: string
}

/** Sección de la landing con su rótulo numerado y el ancho de lectura común. */
export function Seccion({ id, rotulo, children, className = '' }: Props) {
  return (
    <section id={id} className={`relative scroll-mt-24 px-[clamp(20px,5vw,96px)] py-[clamp(96px,12vw,200px)] ${className}`}>
      <div className="mx-auto max-w-[max(1680px,80vw)]">
        <p className="rotulo flex items-center gap-3 text-[12px] text-texto-3 2xl:text-[13px]">
          <span className="h-px w-8 bg-borde" aria-hidden />
          {rotulo}
        </p>
        {children}
      </div>
    </section>
  )
}
