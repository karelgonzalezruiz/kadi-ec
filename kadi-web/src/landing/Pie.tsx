import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { IsotipoPlano } from '../componentes/marca/Logo'
import { LogoPie } from '../componentes/marca/LogoPie'
import { useDatosLanding } from '../datos/api'

const ENLACE = 'text-texto-2 transition-colors duration-200 hover:text-texto'

function Columna({ titulo, children }: { titulo: string; children: ReactNode }) {
  return (
    <div>
      <p className="rotulo text-[11px] text-texto-3 2xl:text-[12px]">{titulo}</p>
      <ul className="mt-5 space-y-3 text-[14.5px] 2xl:text-[16.5px]">{children}</ul>
    </div>
  )
}

/** Pie con columnas y el logo gigante difuminado, cortado por el borde inferior. */
export function Pie() {
  const datos = useDatosLanding()
  return (
    <footer className="relative overflow-hidden border-t border-borde px-[clamp(20px,5vw,96px)] pt-20">
      <div className="mx-auto grid max-w-[max(1680px,80vw)] grid-cols-2 gap-10 md:grid-cols-5">
        <div className="col-span-2">
          <IsotipoPlano className="h-7 text-texto" />
          <p className="mt-6 max-w-[22em] text-[15px] leading-relaxed text-texto-2 2xl:text-[17px]">
            Sistema de alerta temprana de brotes de dengue y leptospirosis para las 24 provincias del Ecuador.
          </p>
        </div>
        <Columna titulo="Producto">
          <li><Link to="/dashboard" className={ENLACE}>Dashboard</Link></li>
          <li><a href="/api/boletin" target="_blank" rel="noreferrer" className={ENLACE}>Boletín semanal</a></li>
          <li><a href="https://t.me/kadi_alertas_bot" target="_blank" rel="noreferrer" className={ENLACE}>Bot de Telegram</a></li>
        </Columna>
        <Columna titulo="Datos">
          <li className="text-texto-2">MSP · Sentinel-1 · CHIRPS</li>
          <li className="text-texto-2">Open-Meteo · INEC</li>
          <li className="text-texto-3">{datos ? `Datos al ${datos.fechaDatos}` : ' '}</li>
        </Columna>
        <Columna titulo="Proyecto">
          <li className="text-texto-2">Karel González</li>
          <li className="text-texto-2">Juan Diego Sotomayor</li>
          <li className="text-texto-3">UEES · Procesamiento Masivo de Datos · 2026</li>
          <li><a href="https://github.com/karelgonzalezruiz/kadi-ec" target="_blank" rel="noreferrer" className={ENLACE}>Código en GitHub ↗</a></li>
        </Columna>
      </div>
      <div aria-hidden className="mx-auto mt-24 max-w-[max(1680px,80vw)] translate-y-[22%]">
        <LogoPie className="block w-full" />
      </div>
    </footer>
  )
}
