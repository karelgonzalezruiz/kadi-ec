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

interface PropsEncabezado {
  /** Número de la sección, en el orden de la barra: "01", "02"… */
  numero: string
  /** Nombre corto de la sección, el mismo que en la barra */
  nombre: string
  children: ReactNode
  /** Centrado por defecto; a la izquierda donde el título comparte pantalla con otra cosa (Fases) */
  alinear?: 'centro' | 'izquierda'
  className?: string
}

/** Encabezado de sección: arriba «01 / Nombre» en mono, debajo el título. Sin subtítulo. */
export function Encabezado({ numero, nombre, children, alinear = 'centro', className = '' }: PropsEncabezado) {
  const centro = alinear === 'centro'
  return (
    <header className={`${centro ? 'text-center' : ''} ${className}`}>
      <p className="rotulo text-[11.5px] text-texto-2 2xl:text-[13px]">{numero} / {nombre}</p>
      <h2 className={`titular mt-5 text-balance text-[clamp(36px,3.6vw,120px)] 2xl:mt-6 ${centro ? 'mx-auto max-w-[15em]' : 'max-w-[11em]'}`}>
        {children}
      </h2>
    </header>
  )
}
