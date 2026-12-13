import { useMemo, useState } from 'react'
import { numero, porcentaje } from '../../datos/formato'
import { Segmentado } from '../componentes/Segmentado'
import { SelectorProvincia } from '../componentes/SelectorProvincia'
import { Detalle, ErrorCarga, Esqueleto, Tarjeta } from '../componentes/Tarjeta'
import { useConsulta } from '../datos/consulta'
import type { ProvinciasGeo, PuntoSerieCompleto, RiesgoProvincia } from '../datos/tipos'
import { rutaRiesgo, useTablero } from '../estado'
import { type Anillo, Anillos } from '../graficos/Anillos'
import { Leyenda } from '../graficos/base'
import { CasosLluvia } from '../graficos/CasosLluvia'
import { LineaProbabilidad } from '../graficos/LineaProbabilidad'
import { type EjeRadar, Radar, type SerieRadar } from '../graficos/Radar'
import { COLOR, habitantes, NOMBRE_REGION } from '../graficos/util'

/** Las seis fuentes del radar: de dónde sale cada dato y cómo se lee. */
const FUENTES = [
  { clave: 'casos', fuente: 'MSP', variable: 'Casos de la semana', unidad: (v: number) => numero(v), valor: (p: PuntoSerieCompleto) => p.casos },
  { clave: 'lluvia', fuente: 'CHIRPS', variable: 'Lluvia', unidad: (v: number) => `${numero(v, 1)} mm`, valor: (p: PuntoSerieCompleto) => p.lluvia_mm },
  { clave: 'agua', fuente: 'Sentinel-1', variable: 'Agua estancada', unidad: (v: number) => `${numero(v, 2)} %`, valor: (p: PuntoSerieCompleto) => p.agua_estancada_pct },
  { clave: 'temp', fuente: 'Open-Meteo', variable: 'Temperatura media', unidad: (v: number) => `${numero(v, 1)} °C`, valor: (p: PuntoSerieCompleto) => p.temp_media_c },
  { clave: 'humedad', fuente: 'Open-Meteo', variable: 'Humedad media', unidad: (v: number) => `${numero(v, 0)} %`, valor: (p: PuntoSerieCompleto) => p.humedad_media_pct },
] as const

const EJES: EjeRadar[] = [
  { clave: 'casos', nombre: 'Casos · MSP' },
  { clave: 'lluvia', nombre: 'Lluvia · CHIRPS' },
  { clave: 'agua', nombre: 'Agua · Sentinel-1' },
  { clave: 'temp', nombre: 'Temperatura' },
  { clave: 'humedad', nombre: 'Humedad' },
  { clave: 'densidad', nombre: 'Densidad · INEC' },
]

const COLORES_COMPARACION = ['#FFFFFF', COLOR.azul, COLOR.cian]

/** Qué porcentaje de las semanas de la historia tuvo un valor menor o igual (0–100). */
function percentil(valor: number | null, historia: (number | null)[]) {
  const h = historia.filter((v): v is number => v != null)
  if (valor == null || h.length === 0) return 0
  return (h.filter(v => v <= valor).length / h.length) * 100
}

function mediana(historia: (number | null)[]) {
  const h = historia.filter((v): v is number => v != null).sort((a, b) => a - b)
  return h.length ? h[Math.floor(h.length / 2)] : null
}

/** Lectura de las fuentes de una provincia: valor de la última semana, lo normal y su percentil. */
function lecturas(serie: PuntoSerieCompleto[] | undefined, densidad: { valor: number; percentil: number } | undefined) {
  if (!serie?.length) return null
  const ultima = serie[serie.length - 1]
  const filas = FUENTES.map(f => {
    const historia = serie.map(p => f.valor(p))
    return { ...f, actual: f.valor(ultima), normal: mediana(historia), percentil: percentil(f.valor(ultima), historia) }
  })
  return { ultima, filas, densidad }
}

function useSerie(enfermedad: string, cod: string | null, horizonte: number | undefined) {
  return useConsulta<PuntoSerieCompleto[]>(cod && horizonte ? `/api/series?enfermedad=${enfermedad}&provincia=${cod}&horizonte=${horizonte}` : null)
}

function Encabezado({ r, poblacion }: { r: RiesgoProvincia | undefined; poblacion: number | undefined }) {
  const { abrirChat } = useTablero()
  return (
    <div className="col-span-12 flex flex-wrap items-center justify-between gap-4">
      <div className="flex flex-wrap items-center gap-4">
        <SelectorProvincia />
        {r && (
          <dl className="flex flex-wrap items-center gap-x-6 gap-y-1 text-[0.8rem]">
            {[['Región', NOMBRE_REGION[r.region] ?? r.region], ['Habitantes', poblacion ? habitantes(poblacion) : '—'], ['Casos por 100 mil', numero(r.tasa100k, 1)]].map(([e, v]) => (
              <div key={e} className="flex items-baseline gap-2">
                <dt className="text-tinta-3">{e}</dt>
                <dd className="cifra font-medium text-tinta">{v}</dd>
              </div>
            ))}
          </dl>
        )}
      </div>
      {r && (
        <button type="button" onClick={() => abrirChat(`¿Por qué ${r.provincia} tiene ese riesgo?`)}
          className="flex h-9 items-center gap-2 rounded-full border border-white/[0.1] px-4 text-[0.78rem] text-tinta-2 transition-colors hover:border-white/25 hover:text-tinta">
          Preguntar a KADI por {r.provincia}
        </button>
      )}
    </div>
  )
}

function Horizontes({ cod }: { cod: string }) {
  const { enfermedad } = useTablero()
  const [activo, setActivo] = useState<string | null>(null)
  const h2 = useConsulta<RiesgoProvincia[]>(rutaRiesgo(enfermedad, 2))
  const h3 = useConsulta<RiesgoProvincia[]>(rutaRiesgo(enfermedad, 3))
  const h4 = useConsulta<RiesgoProvincia[]>(rutaRiesgo(enfermedad, 4))
  const anillos: Anillo[] = [h2, h3, h4].flatMap((c, i) => {
    const r = c.datos?.find(x => x.cod_provincia === cod)
    return r ? [{ clave: `h${i + 2}`, nombre: `En ${i + 2} semanas`, valor: r.probabilidad, nivel: r.nivel }] : []
  })
  const cargando = h2.cargando || h3.cargando || h4.cargando
  return (
    <Tarjeta className="col-span-12 xl:col-span-5" titulo="Riesgo según la anticipación" subtitulo="Probabilidad de brote si se mira a 2, 3 o 4 semanas.">
      {cargando ? <Esqueleto className="h-52" /> : <Anillos anillos={anillos} activo={activo} setActivo={setActivo} />}
    </Tarjeta>
  )
}

function EnElTiempo({ serie, horizonte }: { serie: PuntoSerieCompleto[] | undefined; horizonte: number }) {
  const conProb = (serie ?? []).filter(p => p.probabilidad != null)
  const ultimo = conProb.at(-1)
  const tramo = conProb.slice(-52)
  const anterior = tramo.map(p => serie?.find(q => q.anio === p.anio - 1 && q.semana === p.semana))
  const previo = conProb.at(-2)
  const cambio = ultimo && previo ? (ultimo.probabilidad! - previo.probabilidad!) * 100 : null
  const haceUnAnio = ultimo ? serie?.find(q => q.anio === ultimo.anio - 1 && q.semana === ultimo.semana)?.probabilidad : null

  return (
    <Tarjeta className="col-span-12 xl:col-span-7" titulo="Probabilidad de brote en el tiempo"
      subtitulo={`El pronóstico a ${horizonte} semanas que hizo el modelo cada semana del último año.`}
      accion={<Leyenda items={[{ color: '#fff', nombre: 'Este año', trazo: 'linea' }, { color: COLOR.gris, nombre: 'Año anterior', trazo: 'punteada' }]} />}>
      {!serie ? <Esqueleto className="h-60" /> : (
        <>
          {ultimo && (
            <p className="mb-3 flex flex-wrap items-center gap-x-5 gap-y-1 text-[0.8rem] text-tinta-3">
              {cambio != null && (
                <span>En una semana <span className={`cifra font-medium ${cambio > 0 ? 'text-rojo' : 'text-verde'}`}>
                  {cambio > 0 ? '↑ +' : '↓ −'}{Math.abs(cambio).toFixed(1).replace('.', ',')} pp</span></span>
              )}
              {haceUnAnio != null && <span>Hace un año <span className="cifra font-medium text-tinta">{porcentaje(haceUnAnio)}</span></span>}
            </p>
          )}
          <div className="h-[15rem]"><LineaProbabilidad serie={tramo} anterior={anterior} /></div>
        </>
      )}
    </Tarjeta>
  )
}

function CasosYLluvia({ serie, nombre }: { serie: PuntoSerieCompleto[] | undefined; nombre: string }) {
  const [semanas, setSemanas] = useState(52)
  return (
    <Tarjeta className="col-span-12" titulo={`Casos y lluvia en ${nombre}`}
      subtitulo="Casos de cada semana frente a lo normal para la época y la lluvia."
      accion={
        <div className="flex flex-wrap items-center justify-end gap-4">
          <Leyenda items={[{ color: '#fff', nombre: 'Casos', trazo: 'barra' }, { color: COLOR.rojo, nombre: 'Brote', trazo: 'barra' },
            { color: '#fff', nombre: 'Estimada', trazo: 'rayada' },
            { color: COLOR.amarillo, nombre: 'Umbral endémico', trazo: 'punteada' }, { color: COLOR.azul, nombre: 'Lluvia', trazo: 'linea' }]} />
          <Segmentado tamano="chico" etiqueta="Periodo" valor={semanas} alCambiar={setSemanas}
            opciones={[{ valor: 26, texto: '6 meses' }, { valor: 52, texto: '1 año' }, { valor: 156, texto: '3 años' }, { valor: 400, texto: 'Todo' }]} />
        </div>
      }>
      {!serie ? <Esqueleto className="h-72" /> : <div className="h-[18rem]"><CasosLluvia serie={serie.slice(-semanas)} /></div>}
      <Detalle resumen="¿Qué es el umbral endémico?">
        Lo normal para esa semana del año en la provincia, más dos desviaciones. Si los casos lo pasan, la semana cuenta como brote.
        Las semanas rayadas aún no tienen gaceta y se estiman con las anteriores.
      </Detalle>
    </Tarjeta>
  )
}

function Fuentes({ cod, serie }: { cod: string; serie: PuntoSerieCompleto[] | undefined }) {
  const { riesgo, enfermedad } = useTablero()
  const geo = useConsulta<ProvinciasGeo>('/api/provincias')
  const ordenadas = [...(riesgo.datos ?? [])].sort((a, b) => a.ranking - b.ranking)
  const otras = ordenadas.filter(r => r.cod_provincia !== cod)
  const [comparar, setComparar] = useState<(string | null)[]>([null, null])
  const elegidas = [cod, comparar[0] ?? otras[0]?.cod_provincia ?? null, comparar[1] ?? otras.find(r => r.cod_provincia === '17' && r.cod_provincia !== cod)?.cod_provincia ?? otras[1]?.cod_provincia ?? null]
  const horizonte = riesgo.datos?.[0]?.horizonte
  const s2 = useSerie(enfermedad, elegidas[1], horizonte)
  const s3 = useSerie(enfermedad, elegidas[2], horizonte)

  const densidades = useMemo(() => {
    const props = geo.datos?.features.map(f => f.properties) ?? []
    const todas = props.map(p => p.densidad_hab_km2)
    return new Map(props.map(p => [p.cod_provincia, { valor: p.densidad_hab_km2, percentil: percentil(p.densidad_hab_km2, todas) }]))
  }, [geo.datos])

  const nombre = (c: string | null) => ordenadas.find(r => r.cod_provincia === c)?.provincia ?? ''
  const lect = [lecturas(serie, densidades.get(cod)), lecturas(s2.datos, elegidas[1] ? densidades.get(elegidas[1]) : undefined), lecturas(s3.datos, elegidas[2] ? densidades.get(elegidas[2]) : undefined)]
  const series: SerieRadar[] = lect.flatMap((l, i) => l ? [{
    clave: String(i), nombre: nombre(elegidas[i]), color: COLORES_COMPARACION[i],
    valores: [...l.filas.map(f => f.percentil), l.densidad?.percentil ?? 0],
    detalles: [...l.filas.map(f => f.actual != null ? f.unidad(f.actual) : 'Sin dato'), l.densidad ? `${numero(l.densidad.valor)} hab/km²` : ''],
  }] : [])
  const propia = lect[0]

  return (
    <>
      <Tarjeta className="col-span-12 xl:col-span-6" titulo="Radar de fuentes"
        subtitulo="Qué tan alta está cada fuente esta semana frente a su historia (0 a 100).">
        {series.length === 0 ? <Esqueleto className="h-80" /> : (
          <>
            <div className="flex flex-wrap items-center gap-2 text-[0.76rem] text-tinta-3 sm:flex-nowrap">
              <span className="w-full shrink-0 sm:mr-1 sm:w-auto">Comparar con</span>
              {[1, 2].map(i => (
                <SelectorProvincia key={i} lleno tamano="chico" etiqueta={`Provincia de comparación ${i}`} color={COLORES_COMPARACION[i]}
                  valor={elegidas[i]} excluir={[cod]} alCambiar={v => setComparar(c => i === 1 ? [v, c[1]] : [c[0], v])} />
              ))}
            </div>
            <Radar ejes={EJES} series={series} enfocada="0" relleno />
            <Detalle resumen="¿Cómo se lee?">
              Cada eje es un percentil: qué parte de las semanas desde 2020 tuvo un valor igual o menor. 100 es lo más alto registrado.
            </Detalle>
          </>
        )}
      </Tarjeta>

      <Tarjeta className="col-span-12 xl:col-span-6" titulo="Lo que vio cada fuente"
        subtitulo={propia ? `Semana ${propia.ultima.semana} de ${propia.ultima.anio} en ${nombre(cod)}, frente a su mediana desde 2020.` : 'La última semana con datos.'}>
        {!propia ? <Esqueleto className="h-72" /> : (
          <div className="flex flex-1 flex-col"><table className="h-full w-full flex-1 text-left text-[0.8rem]">
            <thead>
              <tr className="border-b border-white/[0.07] text-[0.76rem] text-tinta-3">
                <th className="py-2.5 pr-3 font-normal">Variable</th>
                <th className="py-2.5 px-3 text-right font-normal">Esta semana</th>
                <th className="py-2.5 pl-3 text-right font-normal">Lo normal</th>
              </tr>
            </thead>
            <tbody>
              {[...propia.filas.map(f => ({ fuente: f.fuente, variable: f.variable, actual: f.actual != null ? f.unidad(f.actual) : '—', normal: f.normal != null ? f.unidad(f.normal) : '—', percentil: f.percentil })),
                ...(propia.densidad ? [{ fuente: 'INEC', variable: 'Densidad de población', actual: `${numero(propia.densidad.valor)} hab/km²`, normal: '—', percentil: propia.densidad.percentil }] : [])]
                .map(f => (
                  <tr key={f.variable} className="border-b border-white/[0.04] last:border-0">
                    <td className="py-3 pr-3 text-tinta-2">{f.variable} <span className="text-tinta-3">· {f.fuente}</span></td>
                    <td className="cifra whitespace-nowrap py-3 px-3 text-right font-medium text-tinta">{f.actual}</td>
                    <td className="cifra whitespace-nowrap py-3 pl-3 text-right text-tinta-3">{f.normal}</td>
                  </tr>
                ))}
            </tbody>
          </table></div>
        )}
        {propia && (
          <Detalle resumen="¿Cuánto pesa cada fuente?">
            El modelo pesa sobre todo los casos y brotes recientes; el clima mueve unos pocos puntos el riesgo de las dos enfermedades.
          </Detalle>
        )}
      </Tarjeta>
    </>
  )
}

export default function Provincia() {
  const { riesgo, provincia, enfermedad } = useTablero()
  const geo = useConsulta<ProvinciasGeo>('/api/provincias')
  const r = riesgo.datos?.find(x => x.cod_provincia === provincia)
  const horizonte = riesgo.datos?.[0]?.horizonte ?? 3
  const serie = useSerie(enfermedad, provincia, riesgo.datos?.[0]?.horizonte)
  const poblacion = geo.datos?.features.find(f => f.properties.cod_provincia === provincia)?.properties.poblacion

  if (riesgo.error) return <ErrorCarga error={riesgo.error} reintentar={riesgo.reintentar} />
  if (serie.error) return <ErrorCarga error={serie.error} reintentar={serie.reintentar} />
  return (
    <div className="grid grid-cols-12 gap-4 2xl:gap-5">
      <Encabezado r={r} poblacion={poblacion} />
      {provincia && <Horizontes cod={provincia} />}
      <EnElTiempo serie={serie.datos} horizonte={horizonte} />
      <CasosYLluvia serie={serie.datos} nombre={r?.provincia ?? 'la provincia'} />
      {provincia && <Fuentes cod={provincia} serie={serie.datos} />}
    </div>
  )
}
