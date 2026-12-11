import { Barra, INDICES } from '../componentes/Barra'
import { Boton } from '../componentes/Boton'
import { KMetalica } from '../componentes/marca/KMetalica'
import { LogoPlano } from '../componentes/marca/Logo'
import { LogoPie } from '../componentes/marca/LogoPie'
import { LogoPuntos } from '../componentes/marca/LogoPuntos'
import { Seccion } from '../componentes/Seccion'

// Página de prueba de la Tarea 3: barra, botones y logos.
export default function Landing() {
  return (
    <>
      <Barra />
      <main id="inicio" className="puntos">
        <div className="grid min-h-dvh place-items-center gap-10 pt-32">
          <KMetalica destello className="h-[28vh]" />
          <div className="flex gap-4">
            <Boton href="/dashboard" flecha="→">Ver dashboard</Boton>
            <Boton variante="cristal" href="#fases">Cómo funciona</Boton>
          </div>
          <div className="flex items-center gap-16">
            <LogoPlano className="h-10 text-texto" />
            <LogoPuntos className="h-16" />
          </div>
          <LogoPie className="w-[80vw]" />
        </div>
        {INDICES.map((i, n) => (
          <Seccion key={i.id} id={i.id} rotulo={`0${n + 1} · ${i.texto}`}>
            <div className="h-[80vh]"><h2 className="titular mt-6 text-6xl">{i.texto}</h2></div>
          </Seccion>
        ))}
      </main>
    </>
  )
}
