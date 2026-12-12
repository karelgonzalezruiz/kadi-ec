import { motion } from 'motion/react'
import { Fragment, useMemo, useState } from 'react'
import { numero } from '../../datos/formato'
import { Kpi, Variacion } from '../componentes/Kpi'
import { ErrorCarga, Esqueleto, Tarjeta } from '../componentes/Tarjeta'
import { useConsulta } from '../datos/consulta'
import type { Alerta, Enfermedad, Estado, Nivel, ProvinciasGeo, PuntoSerieCompleto, RiesgoProvincia } from '../datos/tipos'
import { rutaRiesgo, useTablero } from '../estado'
import { Cifra } from '../graficos/Cifra'
import { Dona } from '../graficos/Dona'
import { MapaEcuador } from '../graficos/MapaEcuador'
import { MiniArea, MiniBarras, MiniCuadros } from '../graficos/Mini'
import { Ranking } from '../graficos/Ranking'
import { COLOR, COLOR_NIVEL, haceCuanto, habitantes, NIVELES, NOMBRE_NIVEL, NOMBRE_REGION } from '../graficos/util'

const NOMBRE_ENFERMEDAD: Record<Enfermedad, string> = { dengue: 'dengue', leptospirosis: 'leptospirosis' }

function lista(nombres: string[], max = 3) {
  if (nombres.length === 0) return 'Ninguna'
  if (nombres.length <= max) return nombres.join(', ').replace(/, ([^,]*)$/, ' y $1')
  return `${nombres.slice(0, max).join(', ')} y ${nombres.length - max} más`
}

function Indicadores() {
  const { riesgo, enfermedad, enVivo } = useTablero()
  const serie = useConsulta<PuntoSerieCompleto[]>(`/api/series?enfermedad=${enfermedad}`)
  const estado = useConsulta<Estado>('/api/estado')
  const alertas = useConsulta<Alerta[]>('/api/alertas?limite=24')

  const datos = riesgo.datos ?? []
  const ordenadas = [...datos].sort((a, b) => a.ranking - b.ranking)
  const altos = ordenadas.filter(r => r.nivel === 'alto')
  const medios = ordenadas.filter(r => r.nivel === 'medio')
  const ultimas = (serie.datos ?? []).slice(-12)
  const actual = ultimas.at(-1)
  const anterior = ultimas.at(-2)
  const historial = [...(alertas.datos ?? [])].reverse()
  const ultimaAlerta = enVivo.alertas[0]?.recibida ?? estado.datos?.ultima_alerta

  return (
    <>
      <div className="col-span-12 sm:col-span-6 xl:col-span-3">
        <Kpi titulo="Provincias en riesgo alto" destino="provincia" textoDestino="Ver la provincia con más riesgo"
          cargando={riesgo.cargando} valor={<Cifra valor={altos.length} />} unidad={`de ${datos.length || 24}`}
          pie={lista(altos.map(r => r.provincia), 2)}
          grafico={<MiniBarras valores={ordenadas.map(r => r.probabilidad)} max={1} colores={ordenadas.map(r => COLOR_NIVEL[r.nivel])} />} />
      </div>
      <div className="col-span-12 sm:col-span-6 xl:col-span-3">
        <Kpi titulo="Provincias en riesgo medio" destino="escenarios" textoDestino="Ver qué mueve el riesgo"
          cargando={riesgo.cargando} valor={<Cifra valor={medios.length} />} unidad={`de ${datos.length || 24}`}
          pie="Probabilidad entre 15 % y 50 %"
          grafico={<MiniCuadros colores={ordenadas.map(r => r.nivel === 'medio' ? COLOR.amarillo : 'rgb(255 255 255 / 0.1)')} />} />
      </div>
      <div className="col-span-12 sm:col-span-6 xl:col-span-3">
        <Kpi titulo={actual ? `Casos de ${NOMBRE_ENFERMEDAD[enfermedad]} · semana ${actual.semana}` : 'Casos de la semana'}
          destino="tendencias" textoDestino="Ver las tendencias del país" cargando={serie.cargando}
          valor={actual ? <Cifra valor={actual.casos} formato={v => numero(Math.round(v))} /> : '—'}
          pie={actual && anterior ? <Variacion actual={actual.casos} anterior={anterior.casos} /> : 'En todo el país'}
          grafico={<MiniArea valores={ultimas.map(p => p.casos)} />} />
      </div>
      <div className="col-span-12 sm:col-span-6 xl:col-span-3">
        <Kpi titulo="Alertas recibidas por Kafka" destino="alertas" textoDestino="Ver las alertas en vivo" cargando={estado.cargando}
          valor={<Cifra valor={(estado.datos?.alertas_registradas ?? 0) + enVivo.alertas.length} formato={v => numero(Math.round(v))} />}
          pie={<span className="flex items-center gap-1.5">
            <span className={`size-1.5 rounded-full ${enVivo.conectado ? 'bg-verde' : 'bg-tinta-3'}`} />
            Última {haceCuanto(ultimaAlerta)}
          </span>}
          grafico={<MiniBarras valores={historial.map(a => a.probabilidad)} max={1} colores={historial.map(a => COLOR_NIVEL[a.nivel])} />} />
      </div>
    </>
  )
}

function Leyenda() {
  return (
    <div className="mt-3 flex flex-wrap items-center gap-x-5 gap-y-2 text-[0.72rem] text-tinta-3">
      {([['bajo', 'menos de 15 %'], ['medio', '15 % a 50 %'], ['alto', '50 % o más']] as [Nivel, string][]).map(([n, t]) => (
        <span key={n} className="flex items-center gap-2">
          <span className="size-2.5 rounded-[3px]" style={{ background: COLOR_NIVEL[n] }} />
          <span className="text-tinta-2">{NOMBRE_NIVEL[n]}</span> {t}
        </span>
      ))}
    </div>
  )
}

function DondeEstaElRiesgo() {
  const { riesgo, enfermedad, elegirProvincia, resaltadas } = useTablero()
  const geo = useConsulta<ProvinciasGeo>('/api/provincias')
  const [hover, setHover] = useState<string | null>(null)
  const [seleccion, setSeleccion] = useState<string | null>(null)
  const horizonte = riesgo.datos?.[0]?.horizonte ?? 3

  const elegir = (cod: string | null) => {
    setSeleccion(cod)
    if (cod) elegirProvincia(cod)
  }

  const error = riesgo.error ?? geo.error
  return (
    <Tarjeta className="col-span-12" titulo="Dónde está el riesgo"
      subtitulo={`Probabilidad de brote de ${NOMBRE_ENFERMEDAD[enfermedad]} a ${horizonte} semanas en cada provincia. Pasa el mouse o elige una para acercarte.`}>
      {error ? <ErrorCarga error={error} reintentar={() => { riesgo.reintentar(); geo.reintentar() }} /> : (
        <div className="grid gap-6 lg:grid-cols-[minmax(0,1.55fr)_minmax(0,1fr)]">
          <div className="flex flex-col">
            <div className="h-[clamp(24rem,38vw,44rem)]">
              {geo.datos && riesgo.datos ? (
                <MapaEcuador geo={geo.datos} riesgo={riesgo.datos} hover={hover} setHover={setHover}
                  seleccion={seleccion} alElegir={elegir} alAbrir={cod => elegirProvincia(cod, true)} resaltadas={resaltadas} />
              ) : <Esqueleto className="size-full" />}
            </div>
            <Leyenda />
          </div>
          <div className="flex h-[clamp(24rem,38vw,44rem)] min-h-0 flex-col lg:border-l lg:border-white/[0.06] lg:pl-6">
            <p className="mono mb-3 text-[0.68rem] uppercase tracking-[0.08em] text-tinta-3">Ranking de provincias</p>
            {riesgo.datos ? (
              <Ranking riesgo={riesgo.datos} hover={hover} setHover={setHover} seleccion={seleccion} alElegir={elegir} />
            ) : <Esqueleto className="flex-1" />}
          </div>
        </div>
      )}
    </Tarjeta>
  )
}

function PorNivel() {
  const { riesgo } = useTablero()
  const datos = [...(riesgo.datos ?? [])].sort((a, b) => a.ranking - b.ranking)
  return (
    <Tarjeta className="col-span-12 xl:col-span-4" titulo="Provincias por nivel" subtitulo="Cuántas provincias hay en cada nivel de riesgo esta semana.">
      {riesgo.cargando ? <Esqueleto className="h-52" /> : (
        <Dona vertical total={datos.length} unidad="provincias"
          porciones={NIVELES.map(n => {
            const del = datos.filter(r => r.nivel === n)
            return { clave: n, nombre: NOMBRE_NIVEL[n], valor: del.length, color: COLOR_NIVEL[n], detalle: lista(del.map(r => r.provincia)) }
          })} />
      )}
    </Tarjeta>
  )
}

type Conteo = Record<Nivel, number>
const vacio = (): Conteo => ({ alto: 0, medio: 0, bajo: 0 })

/** Una barra apilada (100 %) con los tres niveles; al pasar el mouse por un tramo avisa su detalle. */
function BarraNiveles({ conteo, alPasar, fuerte }: { conteo: Conteo; alPasar: (n: Nivel | null) => void; fuerte?: boolean }) {
  const total = NIVELES.reduce((t, n) => t + conteo[n], 0) || 1
  return (
    <div className={`flex w-full gap-[2px] overflow-hidden rounded-[4px] ${fuerte ? 'h-4' : 'h-3'}`} onPointerLeave={() => alPasar(null)}>
      {[...NIVELES].reverse().map((n, i) => conteo[n] > 0 && (
        <motion.span key={n} className="h-full cursor-pointer first:rounded-l-[4px] last:rounded-r-[4px]" style={{ background: COLOR_NIVEL[n] }}
          initial={{ width: 0 }} whileInView={{ width: `${(conteo[n] / total) * 100}%` }} viewport={{ once: true }}
          transition={{ duration: 0.8, delay: 0.1 + i * 0.08, ease: [0.22, 1, 0.36, 1] }}
          onPointerEnter={() => alPasar(n)} />
      ))}
    </div>
  )
}

function PoblacionExpuesta() {
  const { riesgo, enfermedad, horizonte } = useTablero()
  const otra: Enfermedad = enfermedad === 'dengue' ? 'leptospirosis' : 'dengue'
  const riesgoOtra = useConsulta<RiesgoProvincia[]>(rutaRiesgo(otra, horizonte))
  const geo = useConsulta<ProvinciasGeo>('/api/provincias')
  const [foco, setFoco] = useState<{ fila: string; enf: Enfermedad; nivel: Nivel } | null>(null)

  const filas = useMemo(() => {
    const dengue = enfermedad === 'dengue' ? riesgo.datos : riesgoOtra.datos
    const lepto = enfermedad === 'dengue' ? riesgoOtra.datos : riesgo.datos
    if (!dengue || !lepto || !geo.datos) return null
    const nd = new Map(dengue.map(r => [r.cod_provincia, r.nivel])), nl = new Map(lepto.map(r => [r.cod_provincia, r.nivel]))
    const regiones = ['costa', 'sierra', 'amazonia', 'insular']
    const base = [{ clave: 'pais', nombre: 'Todo el país' }, ...regiones.map(r => ({ clave: r, nombre: NOMBRE_REGION[r] }))]
      .map(f => ({ ...f, poblacion: 0, dengue: vacio(), leptospirosis: vacio() }))
    for (const f of geo.datos.features) {
      const p = f.properties
      const d = nd.get(p.cod_provincia), l = nl.get(p.cod_provincia)
      if (!d || !l) continue
      for (const fila of [base[0], base.find(b => b.clave === p.region)]) {
        if (!fila) continue
        fila.poblacion += p.poblacion
        fila.dengue[d] += p.poblacion
        fila.leptospirosis[l] += p.poblacion
      }
    }
    return base
  }, [riesgo.datos, riesgoOtra.datos, geo.datos, enfermedad])

  const error = riesgoOtra.error ?? geo.error
  const pais = filas?.[0]
  const detalle = (() => {
    if (!foco || !filas) return null
    const f = filas.find(x => x.clave === foco.fila)
    if (!f) return null
    const v = f[foco.enf][foco.nivel]
    return `${f.clave === 'pais' ? 'En todo el país' : `En la región ${f.nombre}`}, ${habitantes(v)} (${Math.round((v / (f.poblacion || 1)) * 100)} %) viven en provincias con riesgo ${NOMBRE_NIVEL[foco.nivel].toLowerCase()} de ${foco.enf}.`
  })()

  return (
    <Tarjeta className="col-span-12 xl:col-span-8" titulo="Población expuesta"
      subtitulo="Cuántas personas viven en provincias con riesgo alto, medio o bajo, por región (proyección del INEC)."
      accion={pais && (
        <div className="text-right">
          <p className="cifra text-[1.25rem] leading-none tracking-[-0.03em]">{habitantes(pais.dengue.alto)}</p>
          <p className="mt-1 text-[0.68rem] text-tinta-3">viven en riesgo alto de dengue</p>
        </div>
      )}>
      {error ? <ErrorCarga error={error} reintentar={() => { riesgoOtra.reintentar(); geo.reintentar() }} />
        : !filas ? <Esqueleto className="h-[22rem]" /> : (
          <div className="flex flex-1 flex-col justify-between gap-5">
            <div className="grid grid-cols-[minmax(7rem,0.6fr)_minmax(0,1fr)_minmax(0,1fr)] items-center gap-x-6">
              <span />
              <span className="pb-3 text-[0.78rem] text-tinta-2">Dengue</span>
              <span className="pb-3 text-[0.78rem] text-tinta-2">Leptospirosis</span>
              {filas.map(f => (
                <Fragment key={f.clave}>
                  <div className={`border-t border-white/[0.06] py-4 ${f.clave === 'pais' ? '' : ''}`}>
                    <p className={`text-[0.84rem] ${f.clave === 'pais' ? 'font-medium text-tinta' : 'text-tinta-2'}`}>{f.nombre}</p>
                    <p className="cifra mt-0.5 text-[0.72rem] text-tinta-3">{habitantes(f.poblacion)}</p>
                  </div>
                  {(['dengue', 'leptospirosis'] as Enfermedad[]).map(e => (
                    <div key={e} className="border-t border-white/[0.06] py-4">
                      <BarraNiveles conteo={f[e]} fuerte={f.clave === 'pais'} alPasar={n => setFoco(n ? { fila: f.clave, enf: e, nivel: n } : null)} />
                      {f.clave === 'pais' && (
                        <p className="cifra mt-2 flex gap-3 text-[0.72rem] text-tinta-3">
                          {NIVELES.map(n => <span key={n}><span style={{ color: COLOR_NIVEL[n] }}>{NOMBRE_NIVEL[n]}</span> {habitantes(f[e][n])}</span>)}
                        </p>
                      )}
                    </div>
                  ))}
                </Fragment>
              ))}
            </div>
            <p className="h-[3.25em] overflow-hidden text-[0.78rem] leading-relaxed text-tinta-3" aria-live="polite">
              {detalle ?? 'Cada barra es el 100 % de la población de la fila, repartida por el nivel de riesgo de su provincia. Pasa el mouse por un tramo para ver cuántas personas son.'}
            </p>
          </div>
        )}
    </Tarjeta>
  )
}

export default function Panorama() {
  return (
    <div className="grid grid-cols-12 gap-4 2xl:gap-5">
      <Indicadores />
      <DondeEstaElRiesgo />
      <PorNivel />
      <PoblacionExpuesta />
    </div>
  )
}
