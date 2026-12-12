import { useEffect, useRef, useState } from 'react'
import type { Alerta } from './tipos'

const MAXIMO = 200

export interface EnVivo {
  conectado: boolean
  /** Alertas recibidas desde que se abrió el dashboard, de la más nueva a la más vieja */
  alertas: Alerta[]
}

/** Alertas en vivo por el WebSocket de la API; se reconecta solo si se corta. */
export function useAlertasEnVivo(): EnVivo {
  const [conectado, setConectado] = useState(false)
  const [alertas, setAlertas] = useState<Alerta[]>([])
  const espera = useRef(1000)

  useEffect(() => {
    let socket: WebSocket | null = null
    let reloj: ReturnType<typeof setTimeout> | undefined
    let activo = true

    const abrir = () => {
      const protocolo = location.protocol === 'https:' ? 'wss' : 'ws'
      socket = new WebSocket(`${protocolo}://${location.host}/ws/alertas`)
      socket.onopen = () => { setConectado(true); espera.current = 1000 }
      socket.onmessage = e => {
        try {
          const alerta = JSON.parse(e.data) as Alerta
          setAlertas(a => [alerta, ...a].slice(0, MAXIMO))
        } catch { /* mensaje que no es una alerta */ }
      }
      socket.onclose = () => {
        setConectado(false)
        if (!activo) return
        reloj = setTimeout(abrir, espera.current)
        espera.current = Math.min(espera.current * 2, 30_000)
      }
    }
    abrir()
    return () => {
      activo = false
      clearTimeout(reloj)
      socket?.close()
    }
  }, [])

  return { conectado, alertas }
}
