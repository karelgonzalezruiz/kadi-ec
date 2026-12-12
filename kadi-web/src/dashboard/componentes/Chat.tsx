import { AnimatePresence, motion } from 'motion/react'
import { type FormEvent, type KeyboardEvent, useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { IsotipoPlano } from '../../componentes/marca/Logo'
import { ErrorApi, pedirJson } from '../datos/consulta'
import type { RespuestaChat } from '../datos/tipos'
import { useTablero } from '../estado'
import { Icono, ICONOS } from './Icono'
import { type Mencion, provinciasEn, TextoRico } from './texto'

interface Mensaje {
  rol: 'usuario' | 'asistente'
  texto: string
  herramientas?: string[]
  verificada?: boolean
  /** La explicación de plantilla que se ofrece cuando no hay Ollama */
  plantilla?: boolean
  error?: boolean
}

const HERRAMIENTAS: Record<string, string> = {
  riesgo_provincias: 'Riesgo por provincia',
  explicar_riesgo: 'Por qué ese riesgo',
  serie_casos: 'Serie de casos',
  casos_por_anio: 'Casos por año',
  metricas_modelo: 'Métricas del modelo',
  simular_escenario: 'Simulador',
  alertas_recientes: 'Alertas recientes',
}

/** Lo que el chat va diciendo mientras Qwen consulta (tarda de 10 a 60 s). */
const PASOS = [
  'Leyendo la pregunta',
  'Consultando el riesgo de las provincias',
  'Revisando la serie de casos',
  'Buscando las alertas recientes',
  'Comparando con el modelo',
  'Verificando las cifras con los datos',
  'Redactando la respuesta',
]

const RESORTE = { type: 'spring', duration: 0.55, bounce: 0.14 } as const

function Pensando() {
  const [segundos, setSegundos] = useState(0)
  useEffect(() => {
    const reloj = setInterval(() => setSegundos(s => s + 1), 1000)
    return () => clearInterval(reloj)
  }, [])
  const paso = PASOS[Math.min(Math.floor(segundos / 4), PASOS.length - 1)]
  return (
    <div className="flex items-center gap-3 text-[0.8rem] text-tinta-2" role="status">
      <span className="flex gap-1">
        {[0, 1, 2].map(i => (
          <motion.span key={i} className="size-1.5 rounded-full bg-tinta"
            animate={{ opacity: [0.2, 1, 0.2] }} transition={{ duration: 1.2, repeat: Infinity, delay: i * 0.18 }} />
        ))}
      </span>
      <AnimatePresence mode="wait">
        <motion.span key={paso} initial={{ opacity: 0, y: 4 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -4 }} transition={{ duration: 0.2 }}>
          {paso}…
        </motion.span>
      </AnimatePresence>
      <span className="cifra ml-auto text-tinta-3">{segundos} s</span>
    </div>
  )
}

/**
 * El chat analista: un orbe de cristal con la K, abajo a la derecha, que se transforma en un panel.
 * Se abre con clic, «/» o Ctrl+K; las provincias que nombra la respuesta se iluminan en el mapa y llevan a su ficha.
 */
export function Chat() {
  const { chat, abrirChat, cerrarChat, seccion, riesgo, provincia, enfermedad, elegirProvincia, setResaltadas } = useTablero()
  const [mensajes, setMensajes] = useState<Mensaje[]>([])
  const [borrador, setBorrador] = useState('')
  const [pensando, setPensando] = useState(false)
  const [sinOllama, setSinOllama] = useState(false)
  const caja = useRef<HTMLTextAreaElement>(null)
  const lista = useRef<HTMLDivElement>(null)
  const peticion = useRef<AbortController | null>(null)

  const provincias = useMemo<Mencion[]>(
    () => (riesgo.datos ?? []).map(r => ({ nombre: r.provincia, cod: r.cod_provincia })), [riesgo.datos])
  const nombreProvincia = provincias.find(p => p.cod === provincia)?.nombre ?? 'Guayas'
  const sugeridas = seccion.preguntas.map(p => p.replace('{provincia}', nombreProvincia))

  const preguntar = useCallback(async (texto: string) => {
    const pregunta = texto.trim().slice(0, 1000)
    if (!pregunta || pensando) return
    const conversacion: Mensaje[] = [...mensajes.filter(m => !m.error && !m.plantilla), { rol: 'usuario', texto: pregunta }]
    setMensajes(m => [...m, { rol: 'usuario', texto: pregunta }])
    setBorrador('')
    setPensando(true)
    const control = new AbortController()
    peticion.current = control
    try {
      const r = await pedirJson<RespuestaChat>('/api/chat', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ mensajes: conversacion.slice(-12).map(m => ({ rol: m.rol, texto: m.texto.slice(0, 1000) })) }),
        signal: control.signal,
      })
      setSinOllama(false)
      setMensajes(m => [...m, { rol: 'asistente', texto: r.respuesta, herramientas: r.herramientas, verificada: r.verificada }])
      setResaltadas(provinciasEn(r.respuesta, provincias).map(p => p.cod))
    } catch (e) {
      if (control.signal.aborted) {
        setMensajes(m => [...m, { rol: 'asistente', texto: 'Detuviste la consulta.', error: true }])
      } else if (e instanceof ErrorApi && e.estado === 503) {
        setSinOllama(true)
        setMensajes(m => [...m, { rol: 'asistente', error: true,
          texto: 'El chat necesita Ollama, que no está encendido ahora. Mientras tanto puedo mostrarte la explicación que el sistema arma con sus frases fijas.' }])
      } else {
        setMensajes(m => [...m, { rol: 'asistente', error: true, texto: `No pude responder: ${(e as Error).message}.` }])
      }
    } finally {
      setPensando(false)
      peticion.current = null
    }
  }, [mensajes, pensando, provincias, setResaltadas])

  /** Sin Ollama: la explicación de plantilla de la provincia elegida. */
  const leerPlantilla = useCallback(async () => {
    if (!provincia || pensando) return
    setPensando(true)
    try {
      const r = await pedirJson<{ texto: string; fuente: string }>(`/api/explicacion/texto?enfermedad=${enfermedad}&provincia=${provincia}`)
      setMensajes(m => [...m, { rol: 'asistente', texto: r.texto, plantilla: r.fuente !== 'ollama', herramientas: ['explicar_riesgo'], verificada: true }])
    } catch (e) {
      setMensajes(m => [...m, { rol: 'asistente', error: true, texto: `Tampoco pude leer la explicación: ${(e as Error).message}.` }])
    } finally {
      setPensando(false)
    }
  }, [provincia, enfermedad, pensando])

  // Una pregunta que llega desde otra parte del dashboard se envía sola al abrir.
  const pendiente = useRef<string | null>(null)
  useEffect(() => {
    if (chat.abierto && chat.pregunta && pendiente.current !== chat.pregunta) {
      pendiente.current = chat.pregunta
      void preguntar(chat.pregunta)
    }
    if (!chat.abierto) pendiente.current = null
  }, [chat, preguntar])

  // «/» y Ctrl+K abren; Escape cierra.
  useEffect(() => {
    const tecla = (e: globalThis.KeyboardEvent) => {
      const escribiendo = e.target instanceof HTMLElement && (e.target.isContentEditable || /^(INPUT|TEXTAREA|SELECT)$/.test(e.target.tagName))
      if ((e.key === 'k' && (e.ctrlKey || e.metaKey)) || (e.key === '/' && !escribiendo)) {
        e.preventDefault()
        if (chat.abierto) caja.current?.focus()
        else abrirChat()
      } else if (e.key === 'Escape' && chat.abierto) {
        cerrarChat()
      }
    }
    addEventListener('keydown', tecla)
    return () => removeEventListener('keydown', tecla)
  }, [chat.abierto, abrirChat, cerrarChat])

  useEffect(() => {
    if (chat.abierto) setTimeout(() => caja.current?.focus(), 250)
    else setResaltadas([])
  }, [chat.abierto, setResaltadas])

  useEffect(() => {
    lista.current?.scrollTo({ top: lista.current.scrollHeight, behavior: 'smooth' })
  }, [mensajes, pensando])

  const enviar = (e: FormEvent) => { e.preventDefault(); void preguntar(borrador) }
  const teclaCaja = (e: KeyboardEvent<HTMLTextAreaElement>) => {
    if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); void preguntar(borrador) }
  }
  const irAProvincia = (cod: string) => elegirProvincia(cod, true)

  return (
    <>
      <AnimatePresence>
        {!chat.abierto && (
          <motion.button key="orbe" type="button" layoutId="chat" onClick={() => abrirChat()} transition={RESORTE}
            aria-label="Abrir el chat de KADI (atajo: /)"
            className="group vidrio fixed bottom-[5.5rem] z-50 grid size-[3.6rem] place-items-center rounded-full lg:bottom-8"
            style={{ right: 'max(1rem, calc(var(--margen) / 2 - 1.8rem))' }}>
            {!sinOllama && <span aria-hidden className="absolute inset-0 rounded-full border border-white/40 motion-safe:animate-[respira-orbe_3.2s_ease-in-out_infinite]" />}
            <span aria-hidden className={`absolute inset-[3px] rounded-full ${sinOllama ? 'bg-white/[0.03]' : 'bg-[radial-gradient(circle_at_30%_25%,rgb(255_255_255/0.22),rgb(255_255_255/0.04)_60%)]'}`} />
            <IsotipoPlano className={`relative h-[0.9rem] translate-x-[1.5px] ${sinOllama ? 'opacity-40' : ''}`} />
            <span className="vidrio-denso pointer-events-none absolute right-full mr-3 flex items-center gap-2 whitespace-nowrap rounded-full px-3 py-1.5 text-[0.76rem] text-tinta opacity-0 transition-opacity duration-200 group-hover:opacity-100">
              {sinOllama ? 'Chat sin Ollama' : 'Pregúntale a KADI'}
              <kbd className="cifra rounded border border-white/15 px-1.5 text-[0.68rem] text-tinta-2">/</kbd>
            </span>
          </motion.button>
        )}
      </AnimatePresence>

      <AnimatePresence>
        {chat.abierto && (
          <motion.aside key="panel" layoutId="chat" transition={RESORTE} role="dialog" aria-label="Chat de KADI"
            className="vidrio-denso fixed bottom-3 right-3 top-3 z-50 flex w-[min(30rem,calc(100vw-1.5rem))] flex-col overflow-hidden rounded-[1.6rem]"
            style={{ borderRadius: '1.6rem' }}>
            <motion.div className="flex min-h-0 flex-1 flex-col" initial={{ opacity: 0 }} animate={{ opacity: 1, transition: { delay: 0.18 } }} exit={{ opacity: 0, transition: { duration: 0.1 } }}>
              <header className="flex items-center gap-3 border-b border-white/[0.07] px-5 py-4">
                <span className="grid size-9 place-items-center rounded-full border border-white/12 bg-white/[0.06]">
                  <IsotipoPlano className="h-[0.7rem] translate-x-[1px]" />
                </span>
                <div className="min-w-0 flex-1">
                  <p className="text-[0.92rem] font-medium">Pregúntale a KADI</p>
                  <p className="flex items-center gap-1.5 text-[0.72rem] text-tinta-3">
                    <span className={`size-1.5 rounded-full ${sinOllama ? 'bg-tinta-3' : 'bg-verde'}`} />
                    {sinOllama ? 'Ollama apagado' : 'Qwen en Ollama · responde con los datos de KADI'}
                  </p>
                </div>
                {mensajes.length > 0 && !pensando && (
                  <button type="button" onClick={() => { setMensajes([]); setResaltadas([]) }}
                    className="rounded-full px-2.5 py-1 text-[0.72rem] text-tinta-3 transition-colors hover:bg-white/8 hover:text-tinta">
                    Nueva
                  </button>
                )}
                <button type="button" onClick={cerrarChat} aria-label="Cerrar el chat"
                  className="grid size-8 place-items-center rounded-full text-tinta-2 transition-colors hover:bg-white/8 hover:text-tinta">
                  <Icono d={ICONOS.cerrar} className="size-4" />
                </button>
              </header>

              <div ref={lista} className="flex min-h-0 flex-1 flex-col gap-5 overflow-y-auto px-5 py-5 text-[0.88rem] leading-relaxed text-tinta-2">
                {mensajes.length === 0 && (
                  <div className="mt-auto flex flex-col gap-4">
                    <p className="text-[1.35rem] font-medium leading-snug tracking-[-0.02em] text-tinta">
                      ¿Qué quieres saber del dengue y la leptospirosis?
                    </p>
                    <p className="text-[0.82rem] text-tinta-3">
                      Responde consultando el riesgo, los casos, el modelo y las alertas. Las provincias que nombre se iluminan en el mapa.
                    </p>
                  </div>
                )}

                {mensajes.map((m, i) => m.rol === 'usuario' ? (
                  <motion.div key={i} initial={{ opacity: 0, y: 8 }} animate={{ opacity: 1, y: 0 }}
                    className="ml-auto max-w-[85%] rounded-[1.1rem] rounded-br-[0.35rem] bg-tinta px-4 py-2.5 text-negro">
                    {m.texto}
                  </motion.div>
                ) : (
                  <motion.div key={i} initial={{ opacity: 0, y: 8 }} animate={{ opacity: 1, y: 0 }} className="flex flex-col gap-2.5">
                    <div className={m.error ? 'text-tinta-2' : 'text-tinta/90'}>
                      <TextoRico texto={m.texto} provincias={provincias} alElegir={irAProvincia} />
                    </div>
                    {m.error && sinOllama && i === mensajes.length - 1 && (
                      <button type="button" onClick={leerPlantilla}
                        className="self-start rounded-full border border-white/12 px-3.5 py-1.5 text-[0.76rem] text-tinta transition-colors hover:bg-white/8">
                        Leer la explicación de {nombreProvincia}
                      </button>
                    )}
                    {!m.error && (
                      <div className="flex flex-wrap items-center gap-1.5">
                        {m.herramientas?.map(h => (
                          <span key={h} className="cifra rounded-full border border-white/[0.08] bg-white/[0.03] px-2 py-0.5 text-[0.66rem] text-tinta-3">
                            {HERRAMIENTAS[h] ?? h}
                          </span>
                        ))}
                        {m.plantilla && <span className="cifra px-1 text-[0.66rem] text-tinta-3">Explicación de plantilla</span>}
                        {m.verificada !== undefined && (
                          <span className={`cifra flex items-center gap-1 px-1 text-[0.66rem] ${m.verificada ? 'text-verde' : 'text-amarillo'}`}>
                            <span className={`size-1.5 rounded-full ${m.verificada ? 'bg-verde' : 'bg-amarillo'}`} />
                            {m.verificada ? 'Cifras verificadas con los datos' : 'Revisa las cifras: alguna no sale de los datos'}
                          </span>
                        )}
                      </div>
                    )}
                  </motion.div>
                ))}

                {pensando && <Pensando />}
              </div>

              <div className="border-t border-white/[0.07] px-4 pb-4 pt-3">
                {!pensando && (
                  <div className="mb-3 flex flex-wrap gap-1.5">
                    {sugeridas.map(s => (
                      <button key={s} type="button" onClick={() => void preguntar(s)}
                        className="rounded-full border border-white/[0.09] bg-white/[0.03] px-3 py-1.5 text-left text-[0.74rem] text-tinta-2 transition-colors hover:border-white/20 hover:text-tinta">
                        {s}
                      </button>
                    ))}
                  </div>
                )}
                <form onSubmit={enviar} className="flex items-end gap-2 rounded-[1.2rem] border border-white/[0.1] bg-white/[0.04] p-1.5 pl-4 focus-within:border-white/25">
                  <textarea ref={caja} value={borrador} onChange={e => setBorrador(e.target.value)} onKeyDown={teclaCaja}
                    rows={1} maxLength={1000} placeholder="Escribe una pregunta…" aria-label="Pregunta para KADI"
                    className="field-sizing-content max-h-40 min-h-9 flex-1 resize-none bg-transparent py-2 text-[0.88rem] text-tinta outline-none placeholder:text-tinta-3" />
                  {pensando ? (
                    <button type="button" onClick={() => peticion.current?.abort()} aria-label="Detener la consulta"
                      className="grid size-9 shrink-0 place-items-center rounded-full border border-white/15 text-tinta transition-colors hover:bg-white/8">
                      <span className="size-2.5 rounded-[2px] bg-tinta" />
                    </button>
                  ) : (
                    <button type="submit" disabled={!borrador.trim()} aria-label="Enviar la pregunta"
                      className="grid size-9 shrink-0 place-items-center rounded-full bg-tinta text-negro transition-opacity disabled:opacity-25">
                      <Icono d={ICONOS.enviar} className="size-4" grosor={1.8} />
                    </button>
                  )}
                </form>
                <p className="cifra mt-2 px-1 text-[0.64rem] text-tinta-3">Enter envía · Shift+Enter nueva línea · Esc cierra</p>
              </div>
            </motion.div>
          </motion.aside>
        )}
      </AnimatePresence>
    </>
  )
}
