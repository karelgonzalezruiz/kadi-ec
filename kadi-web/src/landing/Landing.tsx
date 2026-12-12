import 'lenis/dist/lenis.css'
import Lenis from 'lenis'
import { useEffect, useLayoutEffect, useRef, useState } from 'react'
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

  // La landing siempre se abre desde el comienzo: al llegar del dashboard no hereda su desplazamiento, y al recargar
  // o volver atrás el navegador no repone el anterior (ni siquiera si guardó la página entera en memoria).
  useLayoutEffect(() => {
    const subir = () => window.scrollTo({ top: 0, behavior: 'instant' })
    const alVolver = (e: PageTransitionEvent) => { if (e.persisted) subir() }
    const anterior = history.scrollRestoration
    history.scrollRestoration = 'manual'
    subir()
    window.addEventListener('pageshow', alVolver)
    return () => { window.removeEventListener('pageshow', alVolver); history.scrollRestoration = anterior }
  }, [])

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
