import 'lenis/dist/lenis.css'
import Lenis from 'lenis'
import { useEffect, useState } from 'react'
import { Barra } from '../componentes/Barra'
import { registrarLenis } from '../componentes/desplazamiento'
import { Carga, debeMostrarCarga } from './Carga'
import { EstaSemana } from './EstaSemana'
import { Fases } from './Fases'
import { Fuentes } from './Fuentes'
import { Hero } from './Hero'
import { QueHace } from './QueHace'

export default function Landing() {
  const [cargando, setCargando] = useState(debeMostrarCarga)
  const [conCarga] = useState(cargando)

  // Desplazamiento suave con Lenis, salvo que la persona pida menos movimiento.
  useEffect(() => {
    if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) return
    const lenis = new Lenis({ autoRaf: true, lerp: 0.11 })
    registrarLenis(lenis)
    return () => { registrarLenis(null); lenis.destroy() }
  }, [])

  return (
    <>
      {cargando && <Carga alTerminar={() => setCargando(false)} />}
      <Barra />
      <main className="puntos">
        <Hero retraso={conCarga ? 1.25 : 0.1} />
        <EstaSemana />
        <QueHace />
        <Fuentes />
        <Fases />
      </main>
    </>
  )
}
