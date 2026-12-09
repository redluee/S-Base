export const financeShapes = {
  circle: "M12 2a10 10 0 1 0 .001 0Z",
  square: "M3 3h18v18H3Z",
  triangle: "M12 2L22.5 21H1.5Z",
  diamond: "M12 1L23 12L12 23L1 12Z",
  ring: "M12 2a10 10 0 1 0 .001 0ZM12 7a5 5 0 1 1-.001 0Z",
  thinRing: "M12 2a10 10 0 1 0 .001 0ZM12 4a8 8 0 1 1-.001 0Z",
  half: "M2 16a10 10 0 0 1 20 0Z",
  hexagon: "M12 2l8.66 5v10L12 22l-8.66-5V7Z",
  plus: "M9 2h6v7h7v6h-7v7H9v-7H2V9h7Z",
  quarter: "M3 21V3a18 18 0 0 1 18 18Z",
  frame: "M3 3h18v18H3ZM8 8v8h8V8Z",
} as const;

export type FinanceShape = keyof typeof financeShapes;

/** Solid geometric glyph from the design, filled with currentColor. Size it with `size-*`. */
export function ShapeIcon({ shape, className = "size-4" }: { shape: FinanceShape; className?: string }) {
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true" className={`shrink-0 ${className}`}>
      <path d={financeShapes[shape]} fill="currentColor" fillRule="evenodd" />
    </svg>
  );
}
