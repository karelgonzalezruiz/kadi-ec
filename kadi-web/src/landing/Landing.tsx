import 'lenis/dist/lenis.css'
import Lenis from 'lenis'
import { useEffect, useRef, useState } from 'react'
import { Estrellas } from '../dashboard/componentes/Estrellas'
import { useLuzTarjetas } from '../dashboard/componentes/Tarjeta'
import { Barra } from '../componentes/Barra'
import { registrarLenis } from '../componentes/desplazamiento'
import { Carga, debeMostrarCarga } from './Carga'
import { EstaSemana } from './EstaSemana'
import { Fases } from './Fases'
import { Fuentes } from './Fuentes'
import { Blog } from './Blog'
import { Cierre } from './Cierre'
import { Hero } from './Hero'
import { Numeros } from './Numeros'
import { Pie } from './Pie'
import { QueHace } from './QueHace'

export default function Landing() {
  const [cargando, setCargando] = useState(debeMostrarCarga)
  const [conCarga] = useState(cargando)
  const raiz = useRef<HTMLElement>(null)
  useLuzTarjetas(raiz)

  // Desplazamiento suave con Lenis, salvo que la persona pida menos movimiento.
  useEffect(() => {
    if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) return
    const lenis = new Lenis({ autoRaf: true, lerp: 0.11 })
    registrarLenis(lenis)
    return () => { registrarLenis(null); lenis.destroy() }
  }, [])

  return (
    <div className="relative isolate">
      {cargando && <Carga alTerminar={() => setCargando(false)} />}
      <Barra />
      <Estrellas />
      <main ref={raiz} className="relative">
        <Hero retraso={conCarga ? 1.25 : 0.1} />
        <EstaSemana />
        <QueHace />
        <Fuentes />
        <Fases />
        <Numeros />
        <Blog />
        <Cierre />
      </main>
      <Pie />
    </div>
  )
}
