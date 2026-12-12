import { useMemo, useState } from 'react'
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
import { type EnlaceFlujo, type NodoFlujo, Sankey } from '../graficos/Sankey'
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

function PoblacionExpuesta() {
  const { riesgo, enfermedad, horizonte } = useTablero()
  const otra: Enfermedad = enfermedad === 'dengue' ? 'leptospirosis' : 'dengue'
  const riesgoOtra = useConsulta<RiesgoProvincia[]>(rutaRiesgo(otra, horizonte))
  const geo = useConsulta<ProvinciasGeo>('/api/provincias')

  const flujo = useMemo(() => {
    const dengue = enfermedad === 'dengue' ? riesgo.datos : riesgoOtra.datos
    const lepto = enfermedad === 'dengue' ? riesgoOtra.datos : riesgo.datos
    if (!dengue || !lepto || !geo.datos) return null
    const nivelDe = (rs: RiesgoProvincia[]) => new Map(rs.map(r => [r.cod_provincia, r.nivel]))
    const nd = nivelDe(dengue), nl = nivelDe(lepto)
    const regiones = ['costa', 'sierra', 'amazonia', 'insular']
    const nodos: NodoFlujo[] = [
      ...regiones.map((r, i) => ({ id: `r-${r}`, nombre: NOMBRE_REGION[r], color: 'rgb(255 255 255 / 0.85)', columna: 0, orden: i })),
      ...NIVELES.map((n, i) => ({ id: `d-${n}`, nombre: NOMBRE_NIVEL[n], color: COLOR_NIVEL[n], columna: 1, orden: i })),
      ...NIVELES.map((n, i) => ({ id: `l-${n}`, nombre: NOMBRE_NIVEL[n], color: COLOR_NIVEL[n], columna: 2, orden: i })),
    ]
    const suma = new Map<string, number>()
    const sumar = (k: string, v: number) => suma.set(k, (suma.get(k) ?? 0) + v)
    let total = 0
    for (const f of geo.datos.features) {
      const p = f.properties
      const d = nd.get(p.cod_provincia), l = nl.get(p.cod_provincia)
      if (!d || !l) continue
      sumar(`r-${p.region}|d-${d}`, p.poblacion)
      sumar(`d-${d}|l-${l}`, p.poblacion)
      total += p.poblacion
    }
    const enlaces: EnlaceFlujo[] = [...suma].map(([k, valor]) => {
      const [origen, destino] = k.split('|')
      return { origen, destino, valor }
    })
    const enAlto = [...suma].filter(([k]) => k.startsWith('r-') && k.endsWith('d-alto')).reduce((s, [, v]) => s + v, 0)
    const porRegion = (r: string) => [...suma].filter(([k]) => k.startsWith(`r-${r}|`)).reduce((s, [, v]) => s + v, 0)
    const mayor = regiones.map(r => ({ r, valor: suma.get(`r-${r}|d-alto`) ?? 0 })).sort((a, b) => b.valor - a.valor)[0]
    const ejemplo = mayor && mayor.valor > 0 ? { nombre: NOMBRE_REGION[mayor.r], region: porRegion(mayor.r), valor: mayor.valor } : null
    return { nodos, enlaces, total, enAlto, ejemplo }
  }, [riesgo.datos, riesgoOtra.datos, geo.datos, enfermedad])

  const error = riesgoOtra.error ?? geo.error
  return (
    <Tarjeta className="col-span-12 xl:col-span-8" titulo="Población expuesta"
      subtitulo="Cada franja es gente: sale de la región donde vive, pasa por el riesgo de dengue de su provincia y termina en el de leptospirosis. El grosor es la población (proyección del INEC)."
      accion={flujo && (
        <div className="text-right">
          <p className="cifra text-[1.25rem] leading-none tracking-[-0.03em]">{habitantes(flujo.enAlto)}</p>
          <p className="mt-1 text-[0.68rem] text-tinta-3">viven en riesgo alto de dengue</p>
        </div>
      )}>
      {error ? <ErrorCarga error={error} reintentar={() => { riesgoOtra.reintentar(); geo.reintentar() }} />
        : flujo ? (
          <div className="flex flex-1 flex-col gap-4">
          <div className="min-h-[24rem] flex-1">
            <Sankey nodos={flujo.nodos} enlaces={flujo.enlaces} columnas={['Dónde vive', 'Riesgo de dengue', 'Riesgo de leptospirosis']} formato={habitantes}
              describir={(o, d) => {
                const col = d.id.startsWith('d-') ? 'dengue' : 'leptospirosis'
                const desde = o.id.startsWith('d-') ? `Dengue ${o.nombre.toLowerCase()}` : o.nombre
                return `${desde} → ${col} ${d.nombre.toLowerCase()}`
              }} />
          </div>
          {flujo.ejemplo && (
            <p className="text-[0.78rem] leading-relaxed text-tinta-3">
              Por ejemplo: de los <span className="cifra text-tinta-2">{habitantes(flujo.ejemplo.region)}</span> que viven en la {flujo.ejemplo.nombre},{' '}
              <span className="cifra text-tinta-2">{habitantes(flujo.ejemplo.valor)}</span> están en provincias con riesgo alto de dengue. Pasa el mouse por una franja para ver su valor.
            </p>
          )}
          </div>
        ) : <Esqueleto className="h-[24rem]" />}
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
