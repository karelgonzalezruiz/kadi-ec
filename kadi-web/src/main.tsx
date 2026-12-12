import '@fontsource-variable/geist/wght.css'
import '@fontsource-variable/geist-mono/wght.css'
import './estilos/global.css'

import { MotionConfig } from 'motion/react'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { createBrowserRouter, RouterProvider } from 'react-router'

// Cada página baja solo su código: la landing no carga el dashboard ni al revés.
const rutas = createBrowserRouter([
  { path: '/', lazy: async () => ({ Component: (await import('./landing/Landing')).default }) },
  { path: '/dashboard/:seccion?', lazy: async () => ({ Component: (await import('./dashboard/Dashboard')).default }) },
])

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <MotionConfig reducedMotion="user">
      <RouterProvider router={rutas} />
    </MotionConfig>
  </StrictMode>,
)
