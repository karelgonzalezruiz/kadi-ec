import { useReducedMotion } from 'motion/react'
import { useEffect, useRef } from 'react'

// Cada tanto, unos puntos de la cuadrícula del fondo (.puntos: un punto en el centro de cada celda de 18 px)
// se encienden apenas y forman una K pequeña o un tramo de la línea ecuatorial; luego se apagan.

const PASO = 18
const BRILLO = 0.42
const SUBIDA = 450
const QUIETO = 1300
const BAJADA = 1100
const RETRASO_PUNTO = 45

/** La K del logo en 6 × 7 puntos: barra a la izquierda y el brazo que sube hacia la derecha. */
const K = [
  'X....X',
  'X...X.',
  'X..X..',
  'XXX...',
  'X..X..',
  'X...X.',
  'X....X',
]

interface Figura {
  /** Celdas en coordenadas de la cuadrícula del contenedor, con su orden de encendido. */
  puntos: { col: number; fila: number; orden: number }[]
  inicio: number
}

function celdasK(): Figura['puntos'] {
  const puntos: Figura['puntos'] = []
  K.forEach((linea, fila) => [...linea].forEach((c, col) => { if (c === 'X') puntos.push({ col, fila, orden: col + fila * 0.5 }) }))
  return puntos
}

function celdasLinea(largo: number): Figura['puntos'] {
  return Array.from({ length: largo }, (_, col) => ({ col, fila: 0, orden: col }))
}

function duracion(f: Figura) {
  const ultimo = Math.max(...f.puntos.map(p => p.orden))
  return ultimo * RETRASO_PUNTO + SUBIDA + QUIETO + BAJADA
}

/** Capa fija detrás del contenido; el padre debe tener la clase .puntos y crear su propio contexto (isolate). */
export function FondoVivo() {
  const lienzo = useRef<HTMLCanvasElement>(null)
  const reducido = useReducedMotion()

  useEffect(() => {
    const canvas = lienzo.current
    const contenedor = canvas?.parentElement
    if (!canvas || !contenedor || reducido) return
    const ctx = canvas.getContext('2d')
    if (!ctx) return

    let figuras: { figura: Figura; col0: number; fila0: number }[] = []
    let cuadro = 0
    let reloj: ReturnType<typeof setTimeout> | undefined

    const ajustar = () => {
      const escala = Math.min(window.devicePixelRatio || 1, 2)
      canvas.width = window.innerWidth * escala
      canvas.height = window.innerHeight * escala
      ctx.setTransform(escala, 0, 0, escala, 0, 0)
    }

    const dibujar = (ahora: number) => {
      ctx.clearRect(0, 0, window.innerWidth, window.innerHeight)
      const caja = contenedor.getBoundingClientRect()
      figuras = figuras.filter(({ figura }) => ahora - figura.inicio < duracion(figura))
      for (const { figura, col0, fila0 } of figuras) {
        for (const p of figura.puntos) {
          const t = ahora - figura.inicio - p.orden * RETRASO_PUNTO
          if (t <= 0) continue
          const fin = SUBIDA + QUIETO + (Math.max(...figura.puntos.map(q => q.orden)) - p.orden) * RETRASO_PUNTO
          const a = t < SUBIDA ? t / SUBIDA : t < fin ? 1 : Math.max(0, 1 - (t - fin) / BAJADA)
          const x = caja.left + (col0 + p.col) * PASO + PASO / 2
          const y = caja.top + (fila0 + p.fila) * PASO + PASO / 2
          if (y < -PASO || y > window.innerHeight + PASO) continue
          ctx.fillStyle = `rgb(245 243 238 / ${(a * BRILLO).toFixed(3)})`
          ctx.beginPath()
          ctx.arc(x, y, 1.35, 0, Math.PI * 2)
          ctx.fill()
        }
      }
      cuadro = figuras.length > 0 ? requestAnimationFrame(dibujar) : 0
    }

    const nueva = () => {
      if (!document.hidden && figuras.length < 2) {
        const caja = contenedor.getBoundingClientRect()
        const esK = Math.random() < 0.6
        const puntos = esK ? celdasK() : celdasLinea(14 + Math.floor(Math.random() * 16))
        const anchoCeldas = Math.max(...puntos.map(p => p.col)) + 1
        const columnas = Math.floor(caja.width / PASO)
        // Un lugar al azar dentro de la pantalla visible, convertido a celdas del contenedor.
        const col0 = Math.floor(Math.random() * Math.max(1, columnas - anchoCeldas))
        const filaVisible = Math.floor((-caja.top + Math.random() * window.innerHeight * 0.8 + window.innerHeight * 0.1) / PASO)
        figuras.push({ figura: { puntos, inicio: performance.now() }, col0, fila0: Math.max(0, filaVisible) })
        if (!cuadro) cuadro = requestAnimationFrame(dibujar)
      }
      reloj = setTimeout(nueva, 2600 + Math.random() * 3200)
    }

    ajustar()
    window.addEventListener('resize', ajustar)
    reloj = setTimeout(nueva, 1800)
    return () => {
      window.removeEventListener('resize', ajustar)
      clearTimeout(reloj)
      cancelAnimationFrame(cuadro)
    }
  }, [reducido])

  if (reducido) return null
  return <canvas ref={lienzo} aria-hidden className="pointer-events-none fixed inset-0 -z-10 h-dvh w-screen" />
}
