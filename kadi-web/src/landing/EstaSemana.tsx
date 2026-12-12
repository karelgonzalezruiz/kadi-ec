import { motion } from 'motion/react'
import { useState } from 'react'
import { Seccion } from '../componentes/Seccion'
import { useDatosLanding } from '../datos/api'
import { numero, porcentaje } from '../datos/formato'
import { resumenSemana } from '../datos/resumen'
import type { Enfermedad, Nivel, RiesgoProvincia } from '../datos/tipos'
import { COLOR_NIVEL, MapaPuntos } from './mapa/MapaPuntos'

const NOMBRE: Record<Enfermedad, string> = { dengue: 'Dengue', leptospirosis: 'Leptospirosis' }
const NIVEL: Record<Nivel, string> = { alto: 'Alto', medio: 'Medio', bajo: 'Bajo' }

function Fila({ r, resaltada, alResaltar }: { r: RiesgoProvincia; resaltada: boolean; alResaltar: (c: string | null) => void }) {
  return (
    <li onPointerEnter={() => alResaltar(r.cod_provincia)} onPointerLeave={() => alResaltar(null)}
      className={`-mx-3 grid grid-cols-[2ch_1fr_auto] items-center gap-x-4 rounded-xl px-3 py-3 transition-colors duration-200 2xl:py-3.5 ${resaltada ? 'bg-white/[0.05]' : ''}`}>
      <span className="rotulo text-[11px] text-texto-3 2xl:text-[12px]">{String(r.ranking).padStart(2, '0')}</span>
      <span className="min-w-0">
        <span className="block truncate text-[15px] text-texto 2xl:text-[17px]">{r.provincia}</span>
        <span className="mt-2 block h-[3px] w-full overflow-hidden rounded-full bg-white/[0.07]">
          <span className="block h-full rounded-full" style={{ width: `${Math.max(r.probabilidad * 100, 1.5)}%`, background: COLOR_NIVEL[r.nivel], boxShadow: `0 0 10px ${COLOR_NIVEL[r.nivel]}` }} />
        </span>
      </span>
      <span className="text-right">
        <span className="block text-[15px] font-medium tabular-nums text-texto 2xl:text-[17px]">{porcentaje(r.probabilidad)}</span>
        <span className="rotulo mt-1 flex items-center justify-end gap-1.5 text-[10.5px] text-texto-3 2xl:text-[11.5px]">
          <span className="size-1.5 rounded-full" style={{ background: COLOR_NIVEL[r.nivel] }} />
          {NIVEL[r.nivel]}
        </span>
      </span>
    </li>
  )
}

/** Por qué la primera provincia del ranking está donde está, con sus cifras de la última semana. */
function Lectura({ r, enfermedad }: { r: RiesgoProvincia | undefined; enfermedad: Enfermedad }) {
  if (!r) return null
  const sobre = r.casos > r.umbral
  return (
    <div className="tarjeta p-6 sm:col-span-2 lg:col-span-1 2xl:col-span-2 2xl:p-8">
      <p className="rotulo text-[11px] text-texto-3 2xl:text-[12px]">Lectura · {NOMBRE[enfermedad]}</p>
      <p className="mt-4 text-[clamp(15px,0.95vw,22px)] leading-relaxed text-texto-2">
        <span className="text-texto">{r.provincia}</span> encabeza el ranking con {porcentaje(r.probabilidad)}. En la última
        semana con datos registró <span className="text-texto">{numero(r.casos)} casos</span>, {sobre ? 'por encima' : 'por debajo'} de
        su umbral de brote de {numero(r.umbral)}
        {r.lluvia_mm !== null && <>, con {numero(r.lluvia_mm)} mm de lluvia</>}.
      </p>
    </div>
  )
}

/** El mapa de puntos de Ecuador con el riesgo pronosticado y las cinco provincias más altas de cada enfermedad. */
export function EstaSemana() {
  const datos = useDatosLanding()
  const [enfermedad, setEnfermedad] = useState<Enfermedad>('dengue')
  const [resaltada, setResaltada] = useState<string | null>(null)
  if (!datos) return <div id="esta-semana" className="min-h-dvh" />

  const resumen = { dengue: resumenSemana(datos.riesgo.dengue), leptospirosis: resumenSemana(datos.riesgo.leptospirosis) }
  const sobre = resaltada && datos.riesgo[enfermedad].find(r => r.cod_provincia === resaltada)

  return (
    <Seccion id="esta-semana">
      <div className="mt-8 flex flex-wrap items-end justify-between gap-6">
        <h2 className="titular max-w-[14em] text-[clamp(36px,3.6vw,120px)]">
          Ecuador, provincia por provincia
        </h2>
        <p className="max-w-[30em] text-[clamp(15px,0.95vw,22px)] text-texto-2">
          Probabilidad de brote para la semana <span className="text-texto">{resumen.dengue.rango}</span>.
          {datos.respaldo && <span className="text-texto-3"> Datos al {datos.fechaDatos}.</span>}
        </p>
      </div>

      <div className="mt-14 grid grid-cols-1 gap-5 lg:grid-cols-12 2xl:gap-6">
        <div className="tarjeta p-6 lg:col-span-7 2xl:p-8">
          <div className="flex flex-wrap items-center justify-between gap-4 border-b border-white/[0.07] pb-5">
            <div role="tablist" aria-label="Enfermedad" className="isolate flex gap-1 rounded-full border border-white/[0.08] bg-white/[0.03] p-1">
              {(['dengue', 'leptospirosis'] as const).map(e => (
                <button key={e} role="tab" type="button" aria-selected={enfermedad === e} onClick={() => setEnfermedad(e)}
                  className={`relative h-8 rounded-full px-4 text-[13px] font-medium transition-colors duration-200 2xl:h-9 2xl:text-[14px] ${enfermedad === e ? 'text-black' : 'text-texto-2 hover:text-texto'}`}>
                  {enfermedad === e && (
                    <motion.span layoutId="pestana-enfermedad" className="absolute inset-0 -z-10 rounded-full bg-white"
                      transition={{ type: 'spring', duration: 0.45, bounce: 0.15 }} />
                  )}
                  {NOMBRE[e]}
                </button>
              ))}
            </div>
            <p className="rotulo min-h-[1.5em] text-[12px] text-texto-2 2xl:text-[13px]" aria-live="polite">
              {sobre ? <>{sobre.provincia} · <span className="text-texto">{porcentaje(sobre.probabilidad)}</span> · {NIVEL[sobre.nivel]}</>
                : <span className="text-texto-3">Pasa el mouse por una provincia</span>}
            </p>
          </div>
          <div className="mt-8">
            <MapaPuntos riesgo={datos.riesgo[enfermedad]} provincias={datos.provincias}
              resaltada={resaltada} alResaltar={setResaltada} />
          </div>
          <ul className="rotulo mt-6 flex flex-wrap gap-x-6 gap-y-2 text-[11px] text-texto-3 2xl:text-[12px]">
            {([['alto', '50 % o más'], ['medio', '15 a 50 %'], ['bajo', 'menos de 15 %']] as const).map(([n, t]) => (
              <li key={n} className="flex items-center gap-2">
                <span className="size-2 rounded-full" style={{ background: COLOR_NIVEL[n] }} />
                {NIVEL[n]} · {t}
              </li>
            ))}
          </ul>
        </div>

        <div className="grid grid-cols-1 content-start gap-5 sm:grid-cols-2 lg:col-span-5 lg:grid-cols-1 2xl:grid-cols-2 2xl:gap-6">
          {(['dengue', 'leptospirosis'] as const).map(e => (
            <div key={e} className={`tarjeta p-6 transition-opacity duration-300 2xl:p-7 ${enfermedad === e ? '' : 'opacity-60 hover:opacity-100'}`}>
              <button type="button" onClick={() => setEnfermedad(e)} className="w-full text-left">
                <p className="titular text-[clamp(24px,1.7vw,44px)]">{NOMBRE[e]}</p>
                <p className="rotulo mt-2 text-[11px] text-texto-3 2xl:text-[12px]">
                  {resumen[e].altos.length} en alto · {resumen[e].medios.length} en medio
                </p>
              </button>
              <ol className="mt-4">
                {resumen[e].top(5).map(r => (
                  <Fila key={r.cod_provincia} r={r} resaltada={resaltada === r.cod_provincia && enfermedad === e}
                    alResaltar={c => { if (enfermedad === e) setResaltada(c) }} />
                ))}
              </ol>
            </div>
          ))}
          <Lectura r={resumen[enfermedad].top(1)[0]} enfermedad={enfermedad} />
        </div>
      </div>
    </Seccion>
  )
}
