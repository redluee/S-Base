import { create } from "qrcode";

const QUIET = 2;

/** QR code as plain SVG, black on white so every camera reads it. */
export function QrCode({ value, label, className }: { value: string; label: string; className?: string }) {
  const { modules } = create(value, { errorCorrectionLevel: "M" });
  const size = modules.size + QUIET * 2;
  let path = "";
  for (let row = 0; row < modules.size; row++) {
    for (let column = 0; column < modules.size; column++) {
      if (modules.get(row, column)) path += `M${column + QUIET} ${row + QUIET}h1v1h-1z`;
    }
  }
  return (
    <svg viewBox={`0 0 ${size} ${size}`} role="img" aria-label={label} shapeRendering="crispEdges" className={className}>
      <rect width={size} height={size} fill="#fff" />
      <path d={path} fill="#000" />
    </svg>
  );
}
