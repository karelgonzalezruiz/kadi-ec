import { animate, useInView, useReducedMotion } from 'motion/react'
import { useEffect, useRef } from 'react'
import { Encabezado, Seccion } from '../componentes/Seccion'
import { useDatosLanding } from '../datos/api'
import { metricaPrincipal, registrosAnalizados } from '../datos/cifras'
import { numero } from '../datos/formato'
import { QueEsUnBrote } from './QueEsUnBrote'

/** Cifra que sube desde cero la primera vez que entra en pantalla. */
function Contador({ valor, decimales = 0 }: { valor: number; decimales?: number }) {
  const ref = useRef<HTMLSpanElement>(null)
  const visto = useInView(ref, { once: true, amount: 0.6 })
  const reducido = useReducedMotion()
  useEffect(() => {
    const el = ref.current
    if (!el || !visto) return
    if (reducido) { el.textContent = numero(valor, decimales); return }
    const control = animate(0, valor, { duration: 1.4, ease: [0.22, 1, 0.36, 1], onUpdate: v => { el.textContent = numero(v, decimales) } })
    return () => control.stop()
  }, [visto, reducido, valor, decimales])
  return <span ref={ref}>{numero(0, decimales)}</span>
}

function Cifra({ children, sufijo, rotulo, detalle }: { children: React.ReactNode; sufijo?: string; rotulo: string; detalle: string }) {
  return (
    <div className="tarjeta p-7 2xl:p-9">
      <p className="text-[clamp(40px,3.8vw,124px)] font-medium leading-none tracking-[-0.05em] text-texto tabular-nums">
        {children}
        {sufijo && <span className="ml-[0.08em] text-[0.55em] font-normal tracking-normal text-texto-2">{sufijo}</span>}
      </p>
      <p className="mt-6 text-[15px] font-medium text-texto 2xl:text-[17px]">{rotulo}</p>
      <p className="mt-1.5 max-w-[24em] text-[14px] leading-relaxed text-texto-2 2xl:text-[16px]">{detalle}</p>
    </div>
  )
}

/** Resultados en seis cifras, tomadas de la API (o del respaldo), y qué se cuenta como brote. */
export function Numeros() {
  const datos = useDatosLanding()
  const m = datos ? metricaPrincipal(datos.metricas) : undefined
  return (
    <Seccion id="resultados">
      <Encabezado numero="05" nombre="Resultados">Siete años de vigilancia, medidos con datos que el modelo nunca vio</Encabezado>
      {datos && (
        <div className="mt-16 grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-3 2xl:gap-6">
          <Cifra rotulo="Años de datos" detalle="Gacetas semanales del MSP desde la semana 1 de 2020.">2020–26</Cifra>
          <Cifra rotulo="Provincias" detalle="Todo el país, Galápagos incluida, cada semana."><Contador valor={24} /></Cifra>
          <Cifra rotulo="Semanas analizadas" detalle="Una por provincia y enfermedad, con lluvia, clima, radar y población.">
            <Contador valor={registrosAnalizados(datos.riesgo)} />
          </Cifra>
          {m && (
            <Cifra rotulo="Brotes detectados" sufijo="%" detalle="Recall del modelo de dengue a 3 semanas en 2025 y 2026, años que no usó para entrenar.">
              <Contador valor={Math.round(m.recall * 100)} />
            </Cifra>
          )}
          {m && (
            <Cifra rotulo="AUC ROC" detalle="Qué tan bien separa las semanas con brote de las semanas sin brote (1 es perfecto).">
              <Contador valor={m.auc_roc} decimales={2} />
            </Cifra>
          )}
          <Cifra rotulo="Alertas en vivo" detalle="Emitidas por el flujo de Kafka y Spark Structured Streaming.">
            <Contador valor={datos.estado.alertas_registradas} />
          </Cifra>
        </div>
      )}
      {datos && <QueEsUnBrote detalle={datos.detalle} />}
    </Seccion>
  )
}
