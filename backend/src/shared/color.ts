import type { Scheme } from "./appearance";

type Triple = [number, number, number];

const TEXT_CONTRAST = 4.5;

/** The surface on which an accent is hardest to read: the lightest one of the dark theme, the darkest of the light one. */
const HARDEST_GROUND: Record<Scheme, string> = { dark: "#2e2e31", light: "#e6e9e8" };

export const DARK_INK = "#09090b";
export const LIGHT_INK = "#ffffff";

const toLinear = (channel: number) => (channel <= 0.04045 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4);
const toGamma = (channel: number) => (channel <= 0.0031308 ? channel * 12.92 : 1.055 * channel ** (1 / 2.4) - 0.055);

function linearOf(hex: string): Triple {
  const value = Number.parseInt(hex.slice(1), 16);
  return [toLinear((value >> 16) / 255), toLinear(((value >> 8) & 255) / 255), toLinear((value & 255) / 255)];
}

function luminance([r, g, b]: Triple): number {
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

export function contrast(a: string, b: string): number {
  const [high, low] = [luminance(linearOf(a)), luminance(linearOf(b))].sort((x, y) => y - x);
  return (high + 0.05) / (low + 0.05);
}

function oklabOf([r, g, b]: Triple): Triple {
  const l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
  const m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
  const s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
  return [
    0.2104542553 * l + 0.793617785 * m - 0.0040720468 * s,
    1.9779984951 * l - 2.428592205 * m + 0.4505937099 * s,
    0.0259040371 * l + 0.7827717662 * m - 0.808675766 * s,
  ];
}

function linearFromOklab([lightness, a, b]: Triple): Triple {
  const l = (lightness + 0.3963377774 * a + 0.2158037573 * b) ** 3;
  const m = (lightness - 0.1055613458 * a - 0.0638541728 * b) ** 3;
  const s = (lightness - 0.0894841775 * a - 1.291485548 * b) ** 3;
  return [
    4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
    -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
    -0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s,
  ];
}

/** The colour at another lightness, with as much of its chroma as a screen can show there. */
function atLightness([, a, b]: Triple, lightness: number): string {
  for (let keep = 1; ; keep -= 0.02) {
    const linear = linearFromOklab([lightness, a * Math.max(keep, 0), b * Math.max(keep, 0)]);
    if (keep <= 0 || linear.every((channel) => channel >= -0.0005 && channel <= 1.0005)) {
      const channels = linear.map((channel) => Math.round(toGamma(Math.min(1, Math.max(0, channel))) * 255));
      return `#${channels.map((channel) => channel.toString(16).padStart(2, "0")).join("")}`;
    }
  }
}

/**
 * The colour itself when it can be read as text on every surface of the scheme, otherwise the nearest lightness that
 * can. The ink of the scheme (dark on a light accent, white on a dark one) is then readable on it as well.
 */
export function readableAccent(hex: string, scheme: Scheme): string {
  const ground = HARDEST_GROUND[scheme];
  const lab = oklabOf(linearOf(hex));
  const step = scheme === "dark" ? 0.005 : -0.005;
  let color = hex;
  for (let lightness = lab[0]; !isReadable(color, ground, scheme); lightness += step) {
    color = atLightness(lab, Math.min(1, Math.max(0, lightness + step)));
  }
  return color;
}

function isReadable(color: string, ground: string, scheme: Scheme): boolean {
  const darkSide = luminance(linearOf(color)) < luminance(linearOf(ground));
  return darkSide === (scheme === "light") && contrast(color, ground) >= TEXT_CONTRAST;
}

/** What is drawn on top of a colour that is not changed for the scheme, such as the glyph of a badge. */
export function inkOn(hex: string): string {
  return contrast(hex, DARK_INK) >= TEXT_CONTRAST ? DARK_INK : LIGHT_INK;
}
