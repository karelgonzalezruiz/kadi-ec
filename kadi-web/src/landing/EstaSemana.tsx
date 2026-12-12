import { motion } from 'motion/react'
import { useState } from 'react'
import { useNavigate } from 'react-router'
import { Encabezado, Seccion } from '../componentes/Seccion'
import { MapaEcuador } from '../dashboard/graficos/MapaEcuador'
import { COLOR_NIVEL } from '../dashboard/graficos/util'
import { useDatosLanding } from '../datos/api'
import { numero, porcentaje } from '../datos/formato'
import { resumenSemana } from '../datos/resumen'
import type { Enfermedad, Nivel, RiesgoProvincia } from '../datos/tipos'

const NOMBRE: Record<Enfermedad, string> = { dengue: 'Dengue', leptospirosis: 'Leptospirosis' }
const NIVEL: Record<Nivel, string> = { alto: 'Alto', medio: 'Medio', bajo: 'Bajo' }

function Fila({ r, resaltada, elegida, alResaltar, alElegir }: {
  r: RiesgoProvincia; resaltada: boolean; elegida: boolean; alResaltar: (c: string | null) => void; alElegir: () => void
}) {
  return (
    <li>
      <button type="button" aria-pressed={elegida} onClick={alElegir}
        onPointerEnter={() => alResaltar(r.cod_provincia)} onPointerLeave={() => alResaltar(null)}
        className={`-mx-3 grid w-[calc(100%+1.5rem)] grid-cols-[1fr_auto] items-center gap-x-6 rounded-xl px-3 py-3 text-left transition-colors duration-200 focus-visible:outline-2 focus-visible:outline-white 2xl:py-3.5 ${elegida ? 'bg-white/[0.08]' : resaltada ? 'bg-white/[0.05]' : ''}`}>
      <span className="min-w-0">
        <span className="block truncate text-[15px] text-texto 2xl:text-[17px]">{r.provincia}</span>
        <span className="mt-2 block h-[3px] w-full overflow-hidden rounded-full bg-white/[0.07]">
          <span className="block h-full rounded-full" style={{ width: `${Math.max(r.probabilidad * 100, 1.5)}%`, background: COLOR_NIVEL[r.nivel], boxShadow: `0 0 10px ${COLOR_NIVEL[r.nivel]}` }} />
        </span>
      </span>
      <span className="text-[15px] font-medium tabular-nums text-texto 2xl:text-[17px]">{porcentaje(r.probabilidad)}</span>
      </button>
    </li>
  )
}

/** Por qué la primera provincia del ranking está donde está, con sus cifras de la última semana. */
function Lectura({ r }: { r: RiesgoProvincia | undefined }) {
  if (!r) return null
  const sobre = r.casos > r.umbral
  return (
    <div className="tarjeta p-6 sm:col-span-2 2xl:p-8">
      <p className="text-[clamp(15px,0.95vw,22px)] leading-relaxed text-texto-2">
        <span className="text-texto">{r.provincia}</span> encabeza el ranking con {porcentaje(r.probabilidad)}. En la última
        semana con datos registró <span className="text-texto">{numero(r.casos)} casos</span>, {sobre ? 'por encima' : 'por debajo'} de
        su umbral de brote de {numero(r.umbral)}
        {r.lluvia_mm !== null && <>, con {numero(r.lluvia_mm)} mm de lluvia</>}.
      </p>
    </div>
  )
}

/** El mapa del dashboard con el riesgo pronosticado y las cinco provincias más altas de cada enfermedad.
 *  El mapa toma la altura de la columna derecha: las dos tarjetas de ranking más la lectura. */
export function EstaSemana() {
  const datos = useDatosLanding()
  const navegar = useNavigate()
  const [enfermedad, setEnfermedad] = useState<Enfermedad>('dengue')
  const [resaltada, setResaltada] = useState<string | null>(null)
  const [elegida, setElegida] = useState<string | null>(null)
  if (!datos) return <div id="esta-semana" className="min-h-dvh" />

  const resumen = { dengue: resumenSemana(datos.riesgo.dengue), leptospirosis: resumenSemana(datos.riesgo.leptospirosis) }
  const cambiar = (e: Enfermedad) => { setEnfermedad(e); setElegida(null) }
  // Una provincia de la lista cambia también el mapa a su enfermedad; otro clic en la misma la suelta.
  const elegir = (e: Enfermedad, cod: string) => {
    setEnfermedad(e)
    setElegida(enfermedad === e && elegida === cod ? null : cod)
  }

  return (
    <Seccion id="esta-semana">
      <Encabezado numero="01" nombre="Esta semana">Ecuador, provincia por provincia</Encabezado>

      <div className="mt-14 grid grid-cols-1 gap-5 lg:grid-cols-12 2xl:gap-6">
        <div className="tarjeta flex flex-col p-6 lg:col-span-7 2xl:p-8">
          <div className="flex flex-wrap items-center justify-between gap-4 border-b border-white/[0.07] pb-5">
            <div role="tablist" aria-label="Enfermedad" className="isolate flex gap-1 rounded-full border border-white/[0.08] bg-white/[0.03] p-1">
              {(['dengue', 'leptospirosis'] as const).map(e => (
                <button key={e} role="tab" type="button" aria-selected={enfermedad === e} onClick={() => cambiar(e)}
                  className={`relative h-8 rounded-full px-4 text-[13px] font-medium transition-colors duration-200 2xl:h-9 2xl:text-[14px] ${enfermedad === e ? 'text-black' : 'text-texto-2 hover:text-texto'}`}>
                  {enfermedad === e && (
                    <motion.span layoutId="pestana-enfermedad" className="absolute inset-0 -z-10 rounded-full bg-white"
                      transition={{ type: 'spring', duration: 0.45, bounce: 0.15 }} />
                  )}
                  {NOMBRE[e]}
                </button>
              ))}
            </div>
            <ul className="flex flex-wrap gap-x-5 gap-y-2 text-[13.5px] text-texto-2 2xl:text-[15px]">
              {([['alto', '50 % o más'], ['medio', '15 a 50 %'], ['bajo', 'menos de 15 %']] as const).map(([n, t]) => (
                <li key={n} className="flex items-center gap-2">
                  <span className="size-2 rounded-full" style={{ background: COLOR_NIVEL[n] }} />
                  {NIVEL[n]} · {t}
                </li>
              ))}
            </ul>
          </div>
          <div className="mt-5 h-[26rem] lg:h-auto lg:min-h-0 lg:flex-1">
            <MapaEcuador geo={datos.provincias} riesgo={datos.riesgo[enfermedad]} hover={resaltada} setHover={setResaltada}
              seleccion={elegida} alElegir={setElegida} resaltadas={[]} rotuloIslas={false}
              alAbrir={cod => navegar(`/dashboard/provincia?provincia=${cod}`)} />
          </div>
        </div>

        <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:col-span-5 2xl:gap-6">
          {(['dengue', 'leptospirosis'] as const).map(e => (
            <div key={e} className={`tarjeta p-6 transition-opacity duration-300 2xl:p-7 ${enfermedad === e ? '' : 'opacity-60 hover:opacity-100'}`}>
              <button type="button" onClick={() => cambiar(e)} className="w-full text-left">
                <p className="titular text-[clamp(24px,1.7vw,44px)]">{NOMBRE[e]}</p>
              </button>
              <ol className="mt-4">
                {resumen[e].top(5).map(r => (
                  <Fila key={r.cod_provincia} r={r} resaltada={resaltada === r.cod_provincia && enfermedad === e}
                    elegida={elegida === r.cod_provincia && enfermedad === e}
                    alResaltar={c => { if (enfermedad === e) setResaltada(c) }} alElegir={() => elegir(e, r.cod_provincia)} />
                ))}
              </ol>
            </div>
          ))}
          <Lectura r={resumen[enfermedad].top(1)[0]} />
        </div>
      </div>
    </Seccion>
  )
}
