import { animate, useInView, useReducedMotion } from 'motion/react'
import { useEffect, useRef, useState } from 'react'

/** Número que sube desde cero la primera vez que entra en pantalla y se desliza cuando cambia. */
export function Cifra({ valor, formato = v => String(Math.round(v)), className = '' }: {
  valor: number
  formato?: (v: number) => string
  className?: string
}) {
  const ref = useRef<HTMLSpanElement>(null)
  const visto = useInView(ref, { once: true })
  const reducido = useReducedMotion()
  const [mostrado, setMostrado] = useState(0)
  const actual = useRef(0)

  useEffect(() => {
    if (!visto || reducido) return
    const control = animate(actual.current, valor, {
      duration: 0.9,
      ease: [0.22, 1, 0.36, 1],
      onUpdate: v => { actual.current = v; setMostrado(v) },
    })
    return () => control.stop()
  }, [valor, visto, reducido])

  return <span ref={ref} className={`cifra ${className}`}>{formato(reducido ? valor : mostrado)}</span>
}
