export const DEFAULT_COVER_IMAGE = "/karp-350.jpg";
export const NO_COVER_IMAGE = "none";

export interface CoverSettings {
  image: string;
  blur: number;
  brightness: number;
}

export const DEFAULT_COVER: CoverSettings = { image: DEFAULT_COVER_IMAGE, blur: 0, brightness: 100 };

const VERSION = 2;

export function coverStorageKey(username: string): string {
  return `sbase_dashboard_bg_${username.toLowerCase().trim() || "default"}`;
}

function within(value: unknown, max: number, fallback: number): number {
  return typeof value === "number" && value >= 0 && value <= max ? value : fallback;
}

/**
 * Reads what the user saved. Before version 2 the photo was a full-page background whose blur and brightness
 * were saved for everyone, changed or not; those values do not suit a cover, so only the photo carries over.
 */
export function parseCover(saved: string | null): CoverSettings {
  if (!saved) return DEFAULT_COVER;
  try {
    const parsed = JSON.parse(saved);
    if (!parsed || typeof parsed !== "object") return DEFAULT_COVER;
    const image = typeof parsed.bgImage === "string" && parsed.bgImage ? parsed.bgImage : DEFAULT_COVER.image;
    if (parsed.version !== VERSION) return { ...DEFAULT_COVER, image };
    return {
      image,
      blur: within(parsed.blur, 50, DEFAULT_COVER.blur),
      brightness: within(parsed.brightness, 100, DEFAULT_COVER.brightness),
    };
  } catch {
    return DEFAULT_COVER;
  }
}

export function serializeCover({ image, blur, brightness }: CoverSettings): string {
  return JSON.stringify({ version: VERSION, bgImage: image, blur, brightness });
}
