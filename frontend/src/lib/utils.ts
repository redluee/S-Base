import { clsx, type ClassValue } from "clsx"
import { extendTailwindMerge } from "tailwind-merge"

/** Finance's own text sizes; without this list "text-fin-body" counts as a colour and drops out next to one. */
const FIN_TEXT_SIZES = ["hero", "total", "title", "figure", "amount", "stat", "stat-fit", "step", "body", "meta", "nav"]

const twMerge = extendTailwindMerge({
  extend: { theme: { text: FIN_TEXT_SIZES.map((size) => `fin-${size}`), radius: ["fin-check", "fin-field", "fin-tile", "fin-group", "fin-card", "fin-sheet"] } },
})

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs))
}

