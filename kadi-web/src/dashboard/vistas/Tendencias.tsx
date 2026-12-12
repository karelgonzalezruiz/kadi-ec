import { AnimatePresence, motion } from 'motion/react'
import { useEffect, useState } from 'react'
import { numero } from '../../datos/formato'
import { Segmentado } from '../componentes/Segmentado'
import { ErrorCarga, Esqueleto, Tarjeta } from '../componentes/Tarjeta'
import { consultar, useConsulta } from '../datos/consulta'
import type { Enfermedad, PuntoSerieCompleto, ResumenAnual } from '../datos/tipos'
import { useTablero } from '../estado'
import { Leyenda } from '../graficos/base'
import { BarrasSemanales } from '../graficos/BarrasSemanales'
import { DosSeries } from '../graficos/DosSeries'
import { Estacionalidad } from '../graficos/Estacionalidad'
import { type FilaCalor, MapaCalor } from '../graficos/MapaCalor'
import { COLOR } from '../graficos/util'

const NOMBRE: Record<Enfermedad, string> = { dengue: 'Dengue', leptospirosis: 'Leptospirosis' }

function CasosSemanales({ serie }: { serie: PuntoSerieCompleto[] | undefined }) {
  const { enfermedad } = useTablero()
  const [semanas, setSemanas] = useState(52)
  const [indice, setIndice] = useState<number | null>(null)
  const [tabla, setTabla] = useState(false)
  const dengue = useConsulta<ResumenAnual[]>('/api/resumen?enfermedad=dengue')
  const lepto = useConsulta<ResumenAnual[]>('/api/resumen?enfermedad=leptospirosis')
  const resumen = enfermedad === 'dengue' ? dengue : lepto
  const tramo = (serie ?? []).slice(-semanas)
  const enfocada = indice != null ? tramo[indice] : null
  const total = tramo.reduce((s, p) => s + p.casos, 0)

  return (
    <Tarjeta className="col-span-12" titulo={`Casos de ${NOMBRE[enfermedad].toLowerCase()} en el Ecuador`}
      subtitulo="Casos notificados al MSP cada semana frente a la lluvia media del país."
      accion={
        <Segmentado tamano="chico" etiqueta="Periodo" valor={semanas} alCambiar={v => { setSemanas(v); setIndice(null) }}
          opciones={[{ valor: 26, texto: '6 meses' }, { valor: 52, texto: '1 año' }, { valor: 156, texto: '3 años' }, { valor: 400, texto: 'Todo' }]} />
      }>
      <div className="mb-2 flex items-baseline justify-between text-[0.76rem]">
        <Leyenda items={[{ color: '#fff', nombre: 'Casos por semana', trazo: 'barra' }, { color: COLOR.azul, nombre: 'Lluvia', trazo: 'linea' }]} />
        <AnimatePresence mode="wait" initial={false}>
          <motion.span key={enfocada ? `${enfocada.anio}-${enfocada.semana}` : 'total'} initial={{ opacity: 0, y: 3 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -3 }}
            transition={{ duration: 0.12 }} className="text-tinta-3">
            {enfocada ? <>Semana {enfocada.semana} de {enfocada.anio} <span className="cifra ml-1 text-tinta">{numero(enfocada.casos)} casos</span>
              {enfocada.lluvia_mm != null && <span className="cifra ml-2 text-azul">{numero(enfocada.lluvia_mm, 1)} mm</span>}</>
              : <>Total del periodo <span className="cifra ml-1 text-[0.95rem] font-medium text-tinta">{numero(total)}</span></>}
          </motion.span>
        </AnimatePresence>
      </div>
      {!serie ? <Esqueleto className="h-64" /> : <div className="h-[16rem]"><BarrasSemanales serie={tramo} indice={indice} setIndice={setIndice} /></div>}
      <button type="button" onClick={() => setTabla(t => !t)} aria-expanded={tabla}
        className="mt-4 flex items-center gap-1.5 self-start text-[0.76rem] text-tinta-3 transition-colors hover:text-tinta">
        <svg viewBox="0 0 10 6" aria-hidden className={`h-[6px] w-[10px] transition-transform duration-200 ${tabla ? '' : '-rotate-90'}`}>
          <path d="M1 1l4 4 4-4" fill="none" stroke="currentColor" strokeWidth="1.4" strokeLinecap="round" />
        </svg>
        {tabla ? 'Ocultar' : 'Ver'} la tabla por año
      </button>
      <AnimatePresence initial={false}>
        {tabla && resumen.datos && (
          <motion.div initial={{ height: 0, opacity: 0 }} animate={{ height: 'auto', opacity: 1 }} exit={{ height: 0, opacity: 0 }} className="overflow-hidden">
            <table className="mt-3 w-full text-left text-[0.8rem]">
              <thead>
                <tr className="border-b border-white/[0.07] text-[0.76rem] text-tinta-3">
                  {['Año', 'Semanas', 'Casos', 'Semanas con brote', 'Máx. provincias en brote', 'Lluvia media'].map((t, i) => (
                    <th key={t} className={`py-2.5 pr-3 font-normal ${i > 0 ? 'text-center' : ''}`}>{t}</th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {[...resumen.datos].reverse().map(r => (
                  <tr key={r.anio} className="border-b border-white/[0.04] last:border-0">
                    <td className="cifra py-2.5 pr-3 text-tinta">{r.anio}</td>
                    <td className="cifra py-2.5 px-3 text-center text-tinta-2">{r.semanas}</td>
                    <td className="cifra py-2.5 px-3 text-center text-tinta">{numero(r.casos)}</td>
                    <td className="cifra py-2.5 px-3 text-center text-tinta-2">{r.semanas_con_brote}</td>
                    <td className="cifra py-2.5 px-3 text-center text-tinta-2">{r.max_provincias_en_brote}</td>
                    <td className="cifra py-2.5 pr-3 text-right text-tinta-2">{r.lluvia_media_mm != null ? `${numero(r.lluvia_media_mm, 1)} mm` : '—'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </motion.div>
        )}
      </AnimatePresence>
    </Tarjeta>
  )
}

function DengueYLepto() {
  const dengue = useConsulta<PuntoSerieCompleto[]>('/api/series?enfermedad=dengue')
  const lepto = useConsulta<PuntoSerieCompleto[]>('/api/series?enfermedad=leptospirosis')
  // Se alinean por semana: la leptospirosis puede ir una semana atrás
  const d = (dengue.datos ?? []).slice(-52)
  const mapaL = new Map((lepto.datos ?? []).map(p => [`${p.anio}-${p.semana}`, p.casos]))
  const filas = d.filter(p => mapaL.has(`${p.anio}-${p.semana}`))
  return (
    <Tarjeta className="col-span-12 xl:col-span-6" titulo="Dengue frente a leptospirosis"
      subtitulo="Casos por semana, cada una con su escala."
      accion={<Leyenda items={[{ color: '#fff', nombre: 'Dengue', trazo: 'linea' }, { color: COLOR.azul, nombre: 'Leptospirosis', trazo: 'linea' }]} />}>
      {dengue.error || lepto.error ? <ErrorCarga error={(dengue.error ?? lepto.error)!} reintentar={() => { dengue.reintentar(); lepto.reintentar() }} />
        : !dengue.datos || !lepto.datos ? <Esqueleto className="h-72" /> : (
          <div className="h-[18rem]">
            <DosSeries etiquetas={filas.map((p, i) => ({ texto: `Semana ${p.semana} · ${p.anio}`, eje: p.semana === 1 ? String(p.anio) : p.semana % 13 === 0 && i > 2 ? `S${p.semana}` : undefined }))}
              a={{ nombre: 'Dengue', color: '#fff', valores: filas.map(p => p.casos) }}
              b={{ nombre: 'Leptospirosis', color: COLOR.azul, valores: filas.map(p => mapaL.get(`${p.anio}-${p.semana}`) ?? 0) }} />
          </div>
        )}
    </Tarjeta>
  )
}

const SEMANAS_CALOR = 26

function CalorProvincias() {
  const { riesgo, enfermedad, elegirProvincia } = useTablero()
  const [filas, setFilas] = useState<{ clave: string; filas: FilaCalor[] } | null>(null)
  const [error, setError] = useState<Error | null>(null)
  const [intento, setIntento] = useState(0)
  const ordenadas = [...(riesgo.datos ?? [])].sort((a, b) => a.ranking - b.ranking)
  const clave = `${enfermedad}|${ordenadas.map(r => r.cod_provincia).join(',')}`

  useEffect(() => {
    if (!ordenadas.length) return
    let vigente = true
    Promise.all(ordenadas.map(r => consultar<PuntoSerieCompleto[]>(`/api/series?enfermedad=${enfermedad}&provincia=${r.cod_provincia}`)
      .then(s => ({ cod: r.cod_provincia, nombre: r.provincia, puntos: s.slice(-SEMANAS_CALOR) }))))
      .then(f => { if (vigente) { setFilas({ clave, filas: f }); setError(null) } }, e => { if (vigente) setError(e) })
    return () => { vigente = false }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [clave, intento])

  return (
    <Tarjeta className="col-span-12" titulo="Semanas en brote por provincia"
      subtitulo={`Las últimas ${SEMANAS_CALOR} semanas de cada provincia, ordenadas por su riesgo actual.`}
      accion={<Leyenda items={[{ color: COLOR.rojo, nombre: 'En brote', trazo: 'barra' }, { color: 'rgb(255 255 255 / 0.4)', nombre: 'Cerca del umbral', trazo: 'barra' }, { color: 'rgb(255 255 255 / 0.08)', nombre: 'Pocos casos', trazo: 'barra' }]} />}>
      {error ? <ErrorCarga error={error} reintentar={() => { setError(null); setIntento(i => i + 1) }} />
        : filas?.clave === clave ? <MapaCalor filas={filas.filas} alElegir={cod => elegirProvincia(cod, true)} /> : <Esqueleto className="h-[30rem]" />}
    </Tarjeta>
  )
}

export default function Tendencias() {
  const { enfermedad } = useTablero()
  const serie = useConsulta<PuntoSerieCompleto[]>(`/api/series?enfermedad=${enfermedad}`)
  return (
    <div className="grid grid-cols-12 gap-4 2xl:gap-5">
      <CasosSemanales serie={serie.datos} />
      <Tarjeta className="col-span-12 xl:col-span-6" titulo="La época del año"
        subtitulo="Casos por semana epidemiológica, un año por línea.">
        {serie.error ? <ErrorCarga error={serie.error} reintentar={serie.reintentar} />
          : serie.datos ? <div className="h-[18rem]"><Estacionalidad serie={serie.datos} /></div> : <Esqueleto className="h-72" />}
      </Tarjeta>
      <DengueYLepto />
      <CalorProvincias />
    </div>
  )
}
