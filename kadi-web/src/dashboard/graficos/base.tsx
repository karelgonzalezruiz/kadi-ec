import type { ReactNode } from 'react'

/** Tooltip de cristal dentro de un gráfico; se acomoda para no salirse por la derecha ni por arriba. */
export function Burbuja({ x, y, ancho, children, lado = 'derecha' }: { x: number; y: number; ancho: number; children: ReactNode; lado?: 'derecha' | 'centro' }) {
  const izquierda = lado === 'centro' ? Math.min(Math.max(8, x - 90), ancho - 188) : (x + 200 > ancho ? x - 196 : x + 14)
  return (
    <div className="vidrio-denso pointer-events-none absolute z-20 w-max min-w-[9rem] max-w-[14rem] rounded-[0.75rem] px-3 py-2 text-[0.74rem]"
      style={{ left: izquierda, top: Math.max(0, y) }}>
      {children}
    </div>
  )
}

/** Fila de un tooltip: punto de color, nombre y valor. */
export function FilaBurbuja({ color, nombre, valor, trazo }: { color: string; nombre: string; valor: ReactNode; trazo?: 'linea' | 'punteada' }) {
  return (
    <div className="mt-1 flex items-center justify-between gap-4">
      <span className="flex items-center gap-1.5 text-tinta-2">
        {trazo ? <span className="w-3 border-t-2" style={{ borderColor: color, borderStyle: trazo === 'punteada' ? 'dashed' : 'solid' }} />
          : <span className="size-1.5 rounded-full" style={{ background: color }} />}
        {nombre}
      </span>
      <span className="cifra text-tinta">{valor}</span>
    </div>
  )
}

/** Líneas horizontales de referencia con su rótulo a la izquierda. */
export function Rejilla({ marcas, y, x0, x1, formato }: { marcas: number[]; y: (v: number) => number; x0: number; x1: number; formato: (v: number) => string }) {
  return (
    <g aria-hidden>
      {marcas.map(m => (
        <g key={m}>
          <line x1={x0} x2={x1} y1={y(m)} y2={y(m)} stroke="rgb(255 255 255 / 0.06)" />
          <text x={x0 - 8} y={y(m)} dy="0.32em" textAnchor="end" className="cifra fill-tinta-3 text-[11px]">{formato(m)}</text>
        </g>
      ))}
    </g>
  )
}

/** Índice del punto más cercano a una posición horizontal, en una serie de paso fijo. */
export function indiceEn(px: number, x0: number, paso: number, n: number) {
  return Math.max(0, Math.min(n - 1, Math.round((px - x0) / paso)))
}

/** Leyenda en línea, arriba a la derecha de una tarjeta. */
export function Leyenda({ items }: { items: { color: string; nombre: string; trazo?: 'linea' | 'punteada' | 'barra' | 'rayada' }[] }) {
  return (
    <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-[0.72rem] text-tinta-3">
      {items.map(i => (
        <span key={i.nombre} className="flex items-center gap-1.5">
          {i.trazo === 'linea' || i.trazo === 'punteada'
            ? <span className="w-3.5 border-t-2" style={{ borderColor: i.color, borderStyle: i.trazo === 'punteada' ? 'dashed' : 'solid' }} />
            : i.trazo === 'rayada'
              ? <span className="h-2.5 w-1.5 rounded-[1px]" style={{ background: `repeating-linear-gradient(45deg, ${i.color} 0 1.5px, transparent 1.5px 3px)` }} />
              : <span className={i.trazo === 'barra' ? 'h-2.5 w-1.5 rounded-[1px]' : 'size-2 rounded-full'} style={{ background: i.color }} />}
          {i.nombre}
        </span>
      ))}
    </div>
  )
}
