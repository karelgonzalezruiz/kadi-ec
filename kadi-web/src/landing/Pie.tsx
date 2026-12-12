import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { IsotipoMetal } from '../componentes/marca/Logo'
import { LogoPie } from '../componentes/marca/LogoPie'

const ENLACE = 'text-texto-2 transition-colors duration-200 hover:text-texto'

function Columna({ titulo, children }: { titulo: string; children: ReactNode }) {
  return (
    <div>
      <p className="text-[14.5px] text-texto-3 2xl:text-[16.5px]">{titulo}</p>
      <ul className="mt-5 space-y-3 text-[14.5px] 2xl:text-[16.5px]">{children}</ul>
    </div>
  )
}

/** Pie con columnas y el logo gigante difuminado, cortado por el borde inferior. */
export function Pie() {
  return (
    <footer className="relative overflow-hidden border-t border-white/[0.07] px-[clamp(20px,4vw,80px)] pt-20">
      <div className="mx-auto grid max-w-[max(1920px,88vw)] grid-cols-2 gap-10 md:grid-cols-4">
        <div className="col-span-2">
          <IsotipoMetal className="h-9" />
          <p className="mt-6 max-w-[22em] text-[15px] leading-relaxed text-texto-2 2xl:text-[17px]">
            Sistema de alerta temprana de brotes de dengue y leptospirosis para las 24 provincias del Ecuador.
          </p>
        </div>
        <Columna titulo="Producto">
          <li><Link to="/dashboard" className={ENLACE}>Dashboard</Link></li>
          <li><a href="/api/boletin" target="_blank" rel="noreferrer" className={ENLACE}>Boletín semanal</a></li>
          <li><a href="https://t.me/kadi_alertas_bot" target="_blank" rel="noreferrer" className={ENLACE}>Bot de Telegram</a></li>
        </Columna>
        <Columna titulo="Proyecto">
          <li className="text-texto-3">UEES · Procesamiento Masivo de Datos</li>
          <li><a href="https://karelgonzalezruiz.github.io/" target="_blank" rel="noreferrer" className={ENLACE}>Karel González ↗</a></li>
          <li><a href="https://jdsotomayorjimenez.github.io/" target="_blank" rel="noreferrer" className={ENLACE}>Juan Diego Sotomayor ↗</a></li>
          <li><a href="https://github.com/karelgonzalezruiz/kadi-ec" target="_blank" rel="noreferrer" className={ENLACE}>Código en GitHub ↗</a></li>
        </Columna>
      </div>
      <div aria-hidden className="mx-auto mt-24 max-w-[max(1920px,88vw)] translate-y-[22%]">
        <LogoPie className="block w-full" />
      </div>
    </footer>
  )
}
