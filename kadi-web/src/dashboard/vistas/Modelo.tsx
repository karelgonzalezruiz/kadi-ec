import { motion } from 'motion/react'
import { useState } from 'react'
import { numero } from '../../datos/formato'
import { Segmentado } from '../componentes/Segmentado'
import { ErrorCarga, Esqueleto, Tarjeta } from '../componentes/Tarjeta'
import { useConsulta } from '../datos/consulta'
import type { Curvas, MetricaModelo } from '../datos/tipos'
import { useTablero } from '../estado'
import { Cifra } from '../graficos/Cifra'
import { Curva } from '../graficos/Curva'
import { type EjeRadar, Radar } from '../graficos/Radar'
import { COLOR } from '../graficos/util'

const MODELOS: Record<string, { nombre: string; color: string; orden: number }> = {
  regresion_logistica: { nombre: 'Regresión logística', color: '#FFFFFF', orden: 0 },
  random_forest: { nombre: 'Random forest', color: COLOR.azul, orden: 1 },
  gbt: { nombre: 'GBT', color: COLOR.cian, orden: 2 },
  ensamble: { nombre: 'Ensamble', color: '#BF5AF2', orden: 3 },
  persistencia: { nombre: 'Persistencia', color: COLOR.grisApagado, orden: 4 },
}
const info = (m: string) => MODELOS[m] ?? { nombre: m, color: COLOR.gris, orden: 9 }

const EJES: EjeRadar[] = [
  { clave: 'recall', nombre: 'Recall', detalle: 'brotes avisados' },
  { clave: 'precision', nombre: 'Precisión', detalle: 'avisos acertados' },
  { clave: 'f1', nombre: 'F1' },
  { clave: 'f2', nombre: 'F2', detalle: 'pesa más el recall' },
  { clave: 'auc_roc', nombre: 'AUC ROC' },
  { clave: 'auc_pr', nombre: 'AUC PR' },
]

const pct = (v: number) => `${numero(v * 100, 1)} %`

function RadarModelos({ filas }: { filas: MetricaModelo[] }) {
  const ganador = filas.find(f => f.ganador)?.modelo ?? filas[0]?.modelo
  const [enfocada, setEnfocada] = useState<string | null>(null)
  const [relleno, setRelleno] = useState(true)
  const sinBase = filas.filter(f => f.modelo !== 'persistencia')
  const foco = enfocada ?? ganador ?? ''
  return (
    <Tarjeta className="col-span-12 xl:col-span-5" titulo="Los modelos, frente a frente"
      subtitulo="Cada eje de 0 a 100, medido en 2025 y 2026 (años que el modelo no vio al entrenar)."
      accion={
        <label className="flex cursor-pointer items-center gap-2 text-[0.74rem] text-tinta-2">
          <input type="checkbox" checked={relleno} onChange={e => setRelleno(e.target.checked)} className="size-3.5 accent-white" />
          Rellenar área
        </label>
      }>
      <Segmentado tamano="chico" etiqueta="Modelo al frente" valor={foco} alCambiar={setEnfocada}
        opciones={sinBase.map(f => ({ valor: f.modelo, texto: f.modelo === 'regresion_logistica' ? 'Logística' : info(f.modelo).nombre, titulo: info(f.modelo).nombre }))} />
      <Radar ejes={EJES} enfocada={foco} relleno={relleno}
        series={sinBase.map(f => ({ clave: f.modelo, nombre: info(f.modelo).nombre, color: info(f.modelo).color,
          valores: EJES.map(e => (f[e.clave as keyof MetricaModelo] as number) * 100) }))} />
    </Tarjeta>
  )
}

function Curvas({ enfermedad, horizonte }: { enfermedad: string; horizonte: number }) {
  const curvas = useConsulta<Curvas>(`/api/metricas/curvas?enfermedad=${enfermedad}&horizonte=${horizonte}`)
  const [tipo, setTipo] = useState<'roc' | 'pr'>('roc')
  const [conjunto, setConjunto] = useState<'prueba' | 'validacion'>('prueba')
  const c = curvas.datos?.conjuntos.find(k => k.conjunto === conjunto)
  return (
    <Tarjeta className="col-span-12 xl:col-span-7" titulo={tipo === 'roc' ? 'Curva ROC' : 'Curva precisión-recall'}
      subtitulo={c ? `${c.desde}–${c.hasta}: ${numero(c.positivos)} semanas con brote y ${numero(c.negativos)} sin brote. Pasa el mouse por la curva.` : 'Cómo cambia el aviso según el umbral.'}
      accion={
        <div className="flex flex-wrap justify-end gap-2">
          <Segmentado tamano="chico" etiqueta="Curva" valor={tipo} alCambiar={setTipo} opciones={[{ valor: 'roc', texto: 'ROC' }, { valor: 'pr', texto: 'Precisión-recall' }]} />
          <Segmentado tamano="chico" etiqueta="Años" valor={conjunto} alCambiar={setConjunto} opciones={[{ valor: 'validacion', texto: '2022–2024' }, { valor: 'prueba', texto: '2025–2026' }]} />
        </div>
      }>
      {curvas.error ? <ErrorCarga error={curvas.error} reintentar={curvas.reintentar} /> : !c ? <Esqueleto className="h-80" /> : (
        <div className="grid flex-1 gap-5 lg:grid-cols-[minmax(0,1fr)_11rem] lg:[grid-template-rows:1fr]">
          <div className="h-full min-h-[21rem]"><Curva conjunto={c} tipo={tipo} /></div>
          <dl className="flex flex-col justify-center gap-5">
            <div>
              <dt className="text-[0.74rem] text-tinta-3">Área bajo la curva</dt>
              <dd className="mt-1"><Cifra valor={(tipo === 'roc' ? c.auc_roc : c.auc_pr) * 100} formato={v => `${numero(v, 1)} %`} className="text-[2rem] font-medium tracking-[-0.04em]" /></dd>
            </div>
            <div>
              <dt className="text-[0.74rem] text-tinta-3">{tipo === 'roc' ? 'Azar' : 'Azar (brotes / semanas)'}</dt>
              <dd className="cifra mt-1 text-[1.1rem] text-tinta-2">{tipo === 'roc' ? '50 %' : pct(c.prevalencia)}</dd>
            </div>
            <div>
              <dt className="flex items-center gap-1.5 text-[0.74rem] text-tinta-3"><span className="size-2 rounded-full bg-amarillo" />Punto de aviso ({pct(c.operacion.umbral)})</dt>
              <dd className="mt-1 text-[0.8rem] leading-relaxed text-tinta-2">
                avisa <span className="cifra text-tinta">{pct(c.operacion.recall)}</span> de los brotes; acierta <span className="cifra text-tinta">{pct(c.operacion.precision)}</span> de sus avisos
              </dd>
            </div>
          </dl>
        </div>
      )}
    </Tarjeta>
  )
}

function Matriz({ m }: { m: MetricaModelo }) {
  const total = m.vp + m.fp + m.fn + m.vn
  const celdas = [
    { clave: 'vp', titulo: 'Brotes avisados', detalle: 'hubo brote y KADI avisó', valor: m.vp, color: COLOR.verde },
    { clave: 'fn', titulo: 'Brotes sin aviso', detalle: 'hubo brote y no avisó', valor: m.fn, color: COLOR.rojo },
    { clave: 'fp', titulo: 'Falsas alarmas', detalle: 'avisó y no hubo brote', valor: m.fp, color: COLOR.amarillo },
    { clave: 'vn', titulo: 'Calma acertada', detalle: 'no avisó y no hubo brote', valor: m.vn, color: COLOR.gris },
  ]
  const [activa, setActiva] = useState<string | null>(null)
  return (
    <Tarjeta className="col-span-12 xl:col-span-5" titulo="Aciertos y errores"
      subtitulo={`Semanas-provincia de 2025 y 2026, avisando desde ${pct(m.umbral)}. En salud pública un brote sin aviso cuesta más que una falsa alarma: por eso se prioriza el recall.`}>
      <div className="mono mb-2 grid grid-cols-[4.5rem_1fr_1fr] gap-2 text-center text-[0.64rem] uppercase tracking-[0.06em] text-tinta-3">
        <span /><span>Hubo brote</span><span>No hubo</span>
      </div>
      <div className="grid flex-1 grid-cols-[4.5rem_1fr_1fr] gap-2">
        {[0, 1].map(fila => (
          <div key={fila} className="contents">
            <span className="mono flex items-center text-[0.64rem] uppercase tracking-[0.06em] text-tinta-3">{fila === 0 ? 'Avisó' : 'No avisó'}</span>
            {(fila === 0 ? [celdas[0], celdas[2]] : [celdas[1], celdas[3]]).map((c, i) => (
              <motion.div key={c.clave} onPointerEnter={() => setActiva(c.clave)} onPointerLeave={() => setActiva(null)}
                initial={{ opacity: 0, scale: 0.96 }} whileInView={{ opacity: activa && activa !== c.clave ? 0.45 : 1, scale: 1 }} viewport={{ once: false }}
                transition={{ duration: 0.4, delay: activa ? 0 : (fila * 2 + i) * 0.08 }}
                className="flex min-h-[7rem] flex-col justify-between rounded-[0.9rem] border border-white/[0.07] bg-white/[0.025] p-4"
                style={{ boxShadow: activa === c.clave ? `inset 0 0 0 1px ${c.color}80, 0 0 24px -8px ${c.color}80` : undefined }}>
                <span className="flex items-center gap-1.5 text-[0.76rem] text-tinta-2"><span className="size-2 rounded-full" style={{ background: c.color }} />{c.titulo}</span>
                <span>
                  <Cifra valor={c.valor} formato={v => numero(Math.round(v))} className="text-[1.7rem] font-medium leading-none tracking-[-0.03em]" />
                  <span className="cifra ml-2 text-[0.74rem] text-tinta-3">{numero((c.valor / total) * 100, 1)} %</span>
                </span>
                <span className="text-[0.7rem] text-tinta-3">{c.detalle}</span>
              </motion.div>
            ))}
          </div>
        ))}
      </div>
    </Tarjeta>
  )
}

function Tabla({ filas }: { filas: MetricaModelo[] }) {
  return (
    <Tarjeta className="col-span-12 xl:col-span-7" titulo="Comparación de modelos"
      subtitulo="Persistencia es la línea base: avisa si esta semana ya hay brote. Gana el de mayor AUC PR en 2022–2024; la tabla lo mide en 2025 y 2026.">
      <div className="overflow-x-auto">
        <table className="w-full min-w-[38rem] text-left text-[0.8rem]">
          <thead>
            <tr className="mono border-b border-white/[0.07] text-[0.66rem] uppercase tracking-[0.06em] text-tinta-3">
              {['Modelo', 'Recall', 'Precisión', 'F1', 'F2', 'AUC ROC', 'AUC PR', 'Brotes', 'Aviso previo'].map((t, i) => (
                <th key={t} className={`py-2.5 pr-3 font-normal ${i > 0 ? 'text-right' : ''}`}>{t}</th>
              ))}
            </tr>
          </thead>
          <tbody>
            {filas.map(f => (
              <tr key={f.modelo} className={`border-b border-white/[0.04] last:border-0 ${f.ganador ? 'bg-white/[0.03]' : ''}`}>
                <td className="py-3 pr-3">
                  <span className="flex items-center gap-2">
                    <span className="size-2 rounded-full" style={{ background: info(f.modelo).color }} />
                    <span className={f.ganador ? 'text-tinta' : 'text-tinta-2'}>{info(f.modelo).nombre}</span>
                    {f.ganador && <span className="mono rounded-full bg-verde/12 px-2 py-0.5 text-[0.62rem] text-verde">en uso</span>}
                    {f.modelo === 'persistencia' && <span className="mono rounded-full border border-white/[0.1] px-2 py-0.5 text-[0.62rem] text-tinta-3">línea base</span>}
                  </span>
                </td>
                {[f.recall, f.precision, f.f1, f.f2, f.auc_roc, f.auc_pr].map((v, i) => (
                  <td key={i} className={`cifra py-3 pr-3 text-right ${f.ganador ? 'text-tinta' : 'text-tinta-2'}`}>{pct(v)}</td>
                ))}
                <td className="cifra py-3 pr-3 text-right text-tinta-2">{f.detectados}/{f.episodios}</td>
                <td className="cifra py-3 pr-3 text-right text-tinta-2">{f.anticipacion_semanas != null ? `${numero(f.anticipacion_semanas, 1)} sem` : '—'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </Tarjeta>
  )
}

export default function Modelo() {
  const { enfermedad, riesgo } = useTablero()
  const metricas = useConsulta<MetricaModelo[]>(`/api/metricas?enfermedad=${enfermedad}`)
  const horizonte = riesgo.datos?.[0]?.horizonte ?? 3
  const filas = (metricas.datos ?? []).filter(m => m.horizonte === horizonte && m.conjunto === 'prueba')
    .sort((a, b) => info(a.modelo).orden - info(b.modelo).orden)
  const ganador = filas.find(f => f.ganador)

  if (metricas.error) return <ErrorCarga error={metricas.error} reintentar={metricas.reintentar} />
  return (
    <div className="grid grid-cols-12 gap-4 2xl:gap-5">
      {filas.length ? <RadarModelos key={enfermedad + horizonte} filas={filas} /> : <Tarjeta className="col-span-12 xl:col-span-5"><Esqueleto className="h-96" /></Tarjeta>}
      <Curvas enfermedad={enfermedad} horizonte={horizonte} />
      {ganador ? <Matriz m={ganador} /> : <Tarjeta className="col-span-12 xl:col-span-5"><Esqueleto className="h-72" /></Tarjeta>}
      {filas.length ? <Tabla filas={filas} /> : <Tarjeta className="col-span-12 xl:col-span-7"><Esqueleto className="h-72" /></Tarjeta>}
    </div>
  )
}
