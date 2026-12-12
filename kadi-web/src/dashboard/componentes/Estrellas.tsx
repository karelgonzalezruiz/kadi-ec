import { useReducedMotion } from 'motion/react'
import { useEffect, useRef } from 'react'

interface Estrella { x: number; y: number; r: number; brillo: number; fase: number; vel: number; prof: number }

/** Fondo de estrellas tenues que titilan y se desplazan apenas con el mouse. Quieto si se pide menos movimiento. */
export function Estrellas() {
  const lienzo = useRef<HTMLCanvasElement>(null)
  const reducido = useReducedMotion()

  useEffect(() => {
    const canvas = lienzo.current
    const ctx = canvas?.getContext('2d')
    if (!canvas || !ctx) return
    let estrellas: Estrella[] = []
    let cuadro = 0
    let mx = 0, my = 0, ox = 0, oy = 0

    const sembrar = () => {
      const escala = Math.min(window.devicePixelRatio || 1, 2)
      canvas.width = innerWidth * escala
      canvas.height = innerHeight * escala
      ctx.setTransform(escala, 0, 0, escala, 0, 0)
      const cantidad = Math.round((innerWidth * innerHeight) / 5200)
      estrellas = Array.from({ length: cantidad }, () => {
        const prof = Math.random()
        return {
          x: Math.random() * innerWidth,
          y: Math.random() * innerHeight,
          r: 0.35 + prof * prof * 1.05,
          brillo: 0.12 + prof * 0.6,
          fase: Math.random() * Math.PI * 2,
          vel: 0.4 + Math.random() * 1.2,
          prof,
        }
      })
    }

    const dibujar = (t: number) => {
      ox += (mx - ox) * 0.04
      oy += (my - oy) * 0.04
      ctx.clearRect(0, 0, innerWidth, innerHeight)
      for (const e of estrellas) {
        const titila = reducido ? 1 : 0.65 + 0.35 * Math.sin(t / 1000 * e.vel + e.fase)
        const x = e.x + ox * e.prof * 14
        const y = e.y + oy * e.prof * 14
        ctx.fillStyle = `rgb(255 255 255 / ${(e.brillo * titila).toFixed(3)})`
        ctx.beginPath()
        ctx.arc(x, y, e.r, 0, Math.PI * 2)
        ctx.fill()
      }
      if (!reducido) cuadro = requestAnimationFrame(dibujar)
    }

    const mover = (ev: PointerEvent) => {
      mx = ev.clientX / innerWidth - 0.5
      my = ev.clientY / innerHeight - 0.5
    }
    const visibilidad = () => {
      cancelAnimationFrame(cuadro)
      if (!document.hidden) cuadro = requestAnimationFrame(dibujar)
    }

    sembrar()
    cuadro = requestAnimationFrame(dibujar)
    const redimensionar = () => { sembrar(); if (reducido) dibujar(0) }
    addEventListener('resize', redimensionar)
    addEventListener('pointermove', mover)
    document.addEventListener('visibilitychange', visibilidad)
    return () => {
      cancelAnimationFrame(cuadro)
      removeEventListener('resize', redimensionar)
      removeEventListener('pointermove', mover)
      document.removeEventListener('visibilitychange', visibilidad)
    }
  }, [reducido])

  return (
    <>
      <canvas ref={lienzo} aria-hidden className="pointer-events-none fixed inset-0 -z-10 h-dvh w-screen" />
      {/* Un resplandor apenas visible detrás del panel */}
      <div aria-hidden className="pointer-events-none fixed inset-0 -z-10 bg-[radial-gradient(60%_45%_at_50%_0%,rgb(255_255_255/0.05),transparent_70%)]" />
    </>
  )
}
