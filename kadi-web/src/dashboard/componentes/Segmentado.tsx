import { motion } from 'motion/react'
import { useId } from 'react'

interface Opcion<T> {
  valor: T
  texto: string
  titulo?: string
  /** Separada de las demás por una línea fina */
  aparte?: boolean
}

interface Props<T> {
  opciones: Opcion<T>[]
  valor: T
  alCambiar: (v: T) => void
  etiqueta: string
  tamano?: 'normal' | 'chico'
}

/** Control segmentado en píldora; la opción activa lleva un fondo blanco que se desliza. */
export function Segmentado<T extends string | number>({ opciones, valor, alCambiar, etiqueta, tamano = 'normal' }: Props<T>) {
  const id = useId()
  const alto = tamano === 'chico' ? 'h-7 px-2.5 text-[0.72rem]' : 'h-8 px-3.5 text-[0.78rem]'
  return (
    <div role="radiogroup" aria-label={etiqueta} className="isolate grid min-w-max auto-cols-fr grid-flow-col rounded-full border border-white/[0.08] bg-white/[0.03] p-[3px]">
      {opciones.map(o => {
        const activa = o.valor === valor
        return (
          <button key={String(o.valor)} type="button" role="radio" aria-checked={activa} title={o.titulo}
            onClick={() => alCambiar(o.valor)}
            className={`relative whitespace-nowrap rounded-full text-center font-medium transition-colors duration-200 ${alto} ${activa ? 'text-negro' : 'text-tinta-2 hover:text-tinta'}`}>
            {o.aparte && <span aria-hidden className="absolute -inset-y-[3px] -left-[2px] w-px bg-white/[0.1]" />}
            {activa && (
              <motion.span layoutId={`seg-${id}`} className="absolute inset-0 -z-10 rounded-full bg-tinta shadow-[0_2px_10px_-2px_rgb(255_255_255/0.35)]"
                transition={{ type: 'spring', duration: 0.42, bounce: 0.15 }} />
            )}
            {o.texto}
          </button>
        )
      })}
    </div>
  )
}
