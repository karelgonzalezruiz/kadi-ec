import { Link } from 'react-router'

/** Marcador hasta que se construya el dashboard. */
export default function Dashboard() {
  return (
    <main className="puntos grid min-h-dvh place-items-center text-center">
      <div>
        <p className="rotulo text-sm text-texto-3">Dashboard</p>
        <h1 className="titular mt-4 text-[clamp(40px,5vw,96px)]">El dashboard llega pronto</h1>
        <Link to="/" className="rotulo mt-8 inline-block text-sm text-texto-2 hover:text-texto">← Volver al inicio</Link>
      </div>
    </main>
  )
}
