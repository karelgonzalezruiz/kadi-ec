import { motion } from 'motion/react'
import { Fragment, useMemo, useState } from 'react'
import { numero } from '../../datos/formato'
import { Kpi, Variacion } from '../componentes/Kpi'
import { ErrorCarga, Esqueleto, Tarjeta } from '../componentes/Tarjeta'
import { useConsulta } from '../datos/consulta'
import type { Enfermedad, Nivel, ProvinciasGeo, PuntoSerieCompleto, RiesgoProvincia } from '../datos/tipos'
import { rutaRiesgo, useTablero } from '../estado'
import { Cifra } from '../graficos/Cifra'
import { MapaEcuador } from '../graficos/MapaEcuador'
import { MiniApilada, MiniArea, MiniBarras, MiniCuadros } from '../graficos/Mini'
import { Ranking } from '../graficos/Ranking'
import { COLOR, COLOR_NIVEL, habitantes, NIVELES, NOMBRE_NIVEL, NOMBRE_REGION } from '../graficos/util'

const NOMBRE_ENFERMEDAD: Record<Enfermedad, string> = { dengue: 'dengue', leptospirosis: 'leptospirosis' }

type Conteo = Record<Nivel, number>
const vacio = (): Conteo => ({ alto: 0, medio: 0, bajo: 0 })

/** Habitantes por nivel de riesgo: de todo el país y de cada región. */
function poblacionPorNivel(riesgo: RiesgoProvincia[], geo: ProvinciasGeo) {
  const nivel = new Map(riesgo.map(r => [r.cod_provincia, r.nivel]))
  const pais = { poblacion: 0, conteo: vacio() }
  const regiones = new Map<string, { poblacion: number; conteo: Conteo }>()
  for (const f of geo.features) {
    const p = f.properties
    const n = nivel.get(p.cod_provincia)
    if (!n) continue
    const region = regiones.get(p.region) ?? { poblacion: 0, conteo: vacio() }
    regiones.set(p.region, region)
    for (const fila of [pais, region]) { fila.poblacion += p.poblacion; fila.conteo[n] += p.poblacion }
  }
  return { pais, regiones }
}

function Indicadores() {
  const { riesgo, enfermedad } = useTablero()
  const serie = useConsulta<PuntoSerieCompleto[]>(`/api/series?enfermedad=${enfermedad}`)
  const geo = useConsulta<ProvinciasGeo>('/api/provincias')

  const datos = riesgo.datos ?? []
  const ordenadas = [...datos].sort((a, b) => a.ranking - b.ranking)
  const altos = ordenadas.filter(r => r.nivel === 'alto')
  const medios = ordenadas.filter(r => r.nivel === 'medio')
  const ultimas = (serie.datos ?? []).slice(-12)
  const actual = ultimas.at(-1)
  const anterior = ultimas.at(-2)
  const poblacion = riesgo.datos && geo.datos ? poblacionPorNivel(riesgo.datos, geo.datos).pais : null

  return (
    <>
      <div className="col-span-12 sm:col-span-6 xl:col-span-3">
        <Kpi titulo="Provincias en riesgo alto" destino="provincia" textoDestino="Ver la provincia con más riesgo"
          cargando={riesgo.cargando} valor={<Cifra valor={altos.length} />} unidad={`de ${datos.length || 24}`}
          grafico={<MiniBarras valores={ordenadas.map(r => r.probabilidad)} max={1} colores={ordenadas.map(r => COLOR_NIVEL[r.nivel])} />} />
      </div>
      <div className="col-span-12 sm:col-span-6 xl:col-span-3">
        <Kpi titulo="Provincias en riesgo medio" destino="escenarios" textoDestino="Ver qué mueve el riesgo"
          cargando={riesgo.cargando} valor={<Cifra valor={medios.length} />} unidad={`de ${datos.length || 24}`}
          grafico={<MiniCuadros colores={ordenadas.map(r => r.nivel === 'medio' ? COLOR.amarillo : 'rgb(255 255 255 / 0.1)')} />} />
      </div>
      <div className="col-span-12 sm:col-span-6 xl:col-span-3">
        <Kpi titulo={actual ? `Casos de ${NOMBRE_ENFERMEDAD[enfermedad]} · semana ${actual.semana}` : 'Casos de la semana'}
          destino="tendencias" textoDestino="Ver las tendencias del país" cargando={serie.cargando}
          valor={actual ? <Cifra valor={actual.casos} formato={v => numero(Math.round(v))} /> : '—'}
          unidad={actual && anterior ? <Variacion actual={actual.casos} anterior={anterior.casos} /> : undefined}
          grafico={<MiniArea valores={ultimas.map(p => p.casos)} />} />
      </div>
      <div className="col-span-12 sm:col-span-6 xl:col-span-3">
        <Kpi titulo="Personas en riesgo alto" destino="provincia" textoDestino="Ver la provincia con más riesgo"
          cargando={!poblacion} valor={poblacion ? habitantes(poblacion.conteo.alto) : '—'}
          grafico={poblacion && <MiniApilada partes={[...NIVELES].reverse().map(n => ({ valor: poblacion.conteo[n], color: COLOR_NIVEL[n] }))} />} />
      </div>
    </>
  )
}

function Leyenda() {
  return (
    <div className="mt-3 flex flex-wrap items-center gap-x-5 gap-y-2 text-[0.74rem] text-tinta-3">
      {([['bajo', 'Menos de 15 %'], ['medio', '15 % a 50 %'], ['alto', '50 % o más']] as [Nivel, string][]).map(([n, t]) => (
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
      subtitulo={`Probabilidad de brote de ${NOMBRE_ENFERMEDAD[enfermedad]} a ${horizonte} semanas en cada provincia.`}>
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
            {riesgo.datos ? (
              <Ranking riesgo={riesgo.datos} hover={hover} setHover={setHover} seleccion={seleccion} alElegir={elegir} />
            ) : <Esqueleto className="flex-1" />}
          </div>
        </div>
      )}
    </Tarjeta>
  )
}

/** Barra apilada (100 %) con los tres niveles; al pasar el mouse por un tramo, su cifra aparece encima. */
function BarraNiveles({ conteo }: { conteo: Conteo }) {
  const [foco, setFoco] = useState<Nivel | null>(null)
  const total = NIVELES.reduce((t, n) => t + conteo[n], 0) || 1
  const orden = [...NIVELES].reverse()
  const tramos = orden.map((n, i) => ({ n, ancho: conteo[n] / total, desde: orden.slice(0, i).reduce((t, m) => t + conteo[m] / total, 0) }))
  const enfocado = tramos.find(t => t.n === foco)
  return (
    <div className="relative" onPointerLeave={() => setFoco(null)}>
      <div className="flex h-3 w-full gap-[2px] overflow-hidden rounded-[4px]">
        {tramos.map(({ n, ancho }, i) => ancho > 0 && (
          <motion.span key={n} className="h-full cursor-pointer first:rounded-l-[4px] last:rounded-r-[4px]"
            style={{ background: COLOR_NIVEL[n], opacity: foco && foco !== n ? 0.45 : 1 }}
            initial={{ width: 0 }} whileInView={{ width: `${ancho * 100}%` }} viewport={{ once: true }}
            transition={{ duration: 0.8, delay: 0.1 + i * 0.08, ease: [0.22, 1, 0.36, 1] }}
            onPointerEnter={() => setFoco(n)} />
        ))}
      </div>
      {enfocado && (
        <span className="vidrio-denso pointer-events-none absolute bottom-full z-10 mb-2 -translate-x-1/2 whitespace-nowrap rounded-[0.6rem] px-2.5 py-1.5 text-[0.76rem]"
          style={{ left: `${Math.min(88, Math.max(12, (enfocado.desde + enfocado.ancho / 2) * 100))}%` }}>
          <span style={{ color: COLOR_NIVEL[enfocado.n] }}>{NOMBRE_NIVEL[enfocado.n]}</span>
          <span className="cifra ml-1.5 text-tinta">{habitantes(conteo[enfocado.n])}</span>
          <span className="ml-1.5 text-tinta-3">{Math.round(enfocado.ancho * 100)} %</span>
        </span>
      )}
    </div>
  )
}

const ENFERMEDADES: Enfermedad[] = ['dengue', 'leptospirosis']
const REGIONES = ['costa', 'sierra', 'amazonia', 'insular']

function PoblacionExpuesta() {
  const { riesgo, enfermedad, horizonte } = useTablero()
  const otra: Enfermedad = enfermedad === 'dengue' ? 'leptospirosis' : 'dengue'
  const riesgoOtra = useConsulta<RiesgoProvincia[]>(rutaRiesgo(otra, horizonte))
  const geo = useConsulta<ProvinciasGeo>('/api/provincias')

  const porEnfermedad = useMemo(() => {
    const dengue = enfermedad === 'dengue' ? riesgo.datos : riesgoOtra.datos
    const lepto = enfermedad === 'dengue' ? riesgoOtra.datos : riesgo.datos
    if (!dengue || !lepto || !geo.datos) return null
    return { dengue: poblacionPorNivel(dengue, geo.datos), leptospirosis: poblacionPorNivel(lepto, geo.datos) }
  }, [riesgo.datos, riesgoOtra.datos, geo.datos, enfermedad])

  const error = riesgoOtra.error ?? geo.error
  // El país va en cifras; las regiones, en barras (así nada se dice dos veces).
  const filas = porEnfermedad && [
    ...REGIONES.filter(r => porEnfermedad.dengue.regiones.has(r)).map(r => ({
      clave: r, nombre: NOMBRE_REGION[r], poblacion: porEnfermedad.dengue.regiones.get(r)!.poblacion,
      conteo: (e: Enfermedad) => porEnfermedad[e].regiones.get(r)?.conteo ?? vacio(),
    })),
  ]

  return (
    <Tarjeta className="col-span-12" titulo="Población expuesta"
      subtitulo="Cuántas personas viven en provincias con riesgo alto, medio o bajo (proyección del INEC).">
      {error ? <ErrorCarga error={error} reintentar={() => { riesgoOtra.reintentar(); geo.reintentar() }} />
        : !filas ? <Esqueleto className="h-[22rem]" /> : (
          <div className="grid grid-cols-[4.8rem_minmax(0,1fr)_minmax(0,1fr)] gap-x-3 sm:grid-cols-[minmax(7rem,0.45fr)_minmax(0,1fr)_minmax(0,1fr)] sm:gap-x-8">
            <span />
            {ENFERMEDADES.map(e => <span key={e} className="pb-3 text-[0.84rem] font-medium text-tinta">{e === 'dengue' ? 'Dengue' : 'Leptospirosis'}</span>)}

            {/* Las cifras del país, en su propia fila */}
            <div className="border-t border-white/[0.06] py-4">
              <p className="text-[0.84rem] font-medium text-tinta">Todo el país</p>
              <p className="cifra mt-0.5 text-[0.74rem] text-tinta-3">{habitantes(porEnfermedad!.dengue.pais.poblacion)}</p>
            </div>
            {ENFERMEDADES.map(e => (
              <div key={e} className="flex flex-wrap gap-x-8 gap-y-3 border-t border-white/[0.06] py-4">
                {NIVELES.map(n => (
                  <div key={n}>
                    <p className="flex items-center gap-1.5 text-[0.76rem] text-tinta-2">
                      <span className="size-2 rounded-full" style={{ background: COLOR_NIVEL[n] }} />{NOMBRE_NIVEL[n]}
                    </p>
                    <p className="cifra mt-1 text-[1.4rem] font-medium leading-none tracking-[-0.03em] text-tinta">{habitantes(porEnfermedad![e].pais.conteo[n])}</p>
                  </div>
                ))}
              </div>
            ))}

            {filas.map(f => (
              <Fragment key={f.clave}>
                <div className="border-t border-white/[0.06] py-4">
                  <p className="text-[0.84rem] text-tinta-2">{f.nombre}</p>
                  <p className="cifra mt-0.5 text-[0.74rem] text-tinta-3">{habitantes(f.poblacion)}</p>
                </div>
                {ENFERMEDADES.map(e => (
                  <div key={e} className="flex items-center border-t border-white/[0.06] py-4 [&>div]:w-full">
                    <BarraNiveles conteo={f.conteo(e)} />
                  </div>
                ))}
              </Fragment>
            ))}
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
      <PoblacionExpuesta />
    </div>
  )
}
