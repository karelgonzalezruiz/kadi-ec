import { motion, useReducedMotion } from 'motion/react'
import { IsotipoMetal } from './Logo'

/**
 * La K dentro de su contenedor, como el ícono de Sypnase: superficie de metal oscuro y un haz de luz que recorre
 * el borde. Lo usan el diagrama de Datos de la landing y el botón del chat del dashboard. «apagado» quita el haz.
 */
export function ContenedorK({ className = '', apagado = false }: { className?: string; apagado?: boolean }) {
  const reducido = useReducedMotion()
  return (
    <div className={`relative aspect-square overflow-hidden rounded-[26%] p-px shadow-[0_40px_90px_-30px_rgb(0_0_0),0_0_70px_-10px_rgb(255_255_255/0.08)] ${className}`}>
      <div aria-hidden className="absolute inset-0 bg-white/[0.12]" />
      {!apagado && (
        <motion.div aria-hidden className="absolute -inset-1/2 bg-[conic-gradient(from_0deg,transparent_0deg,transparent_250deg,rgb(255_255_255/0.85)_330deg,transparent_360deg)]"
          animate={reducido ? undefined : { rotate: 360 }} transition={{ duration: 6, ease: 'linear', repeat: Infinity }} />
      )}
      <div className="relative grid size-full place-items-center rounded-[calc(26%-1px)] bg-[linear-gradient(180deg,#2c2c2c,#161616_60%,#101010)] shadow-[inset_0_1px_0_rgb(255_255_255/0.14),inset_0_-12px_30px_rgb(0_0_0/0.5)]">
        <div aria-hidden className="absolute inset-0 rounded-[inherit] bg-[radial-gradient(60%_50%_at_50%_0%,rgb(255_255_255/0.09),transparent)]" />
        <IsotipoMetal className={`relative w-[54%] drop-shadow-[0_6px_14px_rgb(0_0_0/0.7)] ${apagado ? 'opacity-40' : ''}`} />
      </div>
    </div>
  )
}
