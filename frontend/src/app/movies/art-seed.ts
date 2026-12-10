export const ART_PALETTES = ["blue", "pink", "amber", "lime", "violet"] as const;
export type ArtPalette = (typeof ART_PALETTES)[number];

export const ART_SHAPES = ["circle", "square", "triangle"] as const;
export type ArtShape = (typeof ART_SHAPES)[number];

export interface ArtSeed {
  palette: ArtPalette;
  shape: ArtShape;
  /** Puts the large background disc on the left instead of the right. */
  mirrored: boolean;
}

/** FNV-1a, 32 bit. Stable across runtimes, so server and client render the same art. */
export function hashString(value: string): number {
  let hash = 0x811c9dc5;
  for (let index = 0; index < value.length; index++) {
    hash ^= value.charCodeAt(index);
    hash = Math.imul(hash, 0x01000193) >>> 0;
  }
  return hash >>> 0;
}

/** Deterministic colour, shape and layout for a movie's generative fallback art. */
export function artSeed(tconst: string): ArtSeed {
  const hash = hashString(tconst);
  return {
    palette: ART_PALETTES[hash % ART_PALETTES.length],
    shape: ART_SHAPES[Math.floor(hash / ART_PALETTES.length) % ART_SHAPES.length],
    mirrored: Math.floor(hash / (ART_PALETTES.length * ART_SHAPES.length)) % 2 === 1,
  };
}
