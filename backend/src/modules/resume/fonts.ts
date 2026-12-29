import { join } from "path";
import { mkdir } from "fs/promises";
import type { ResumeGoogleFont } from "../../types/shared";
import { UPLOADS_DIR } from "../../db/paths";
import { CURATED_FONT_IDS, GOOGLE_PREFIX } from "../../shared/resume";
import { AppError, NotFoundError, ValidationError } from "../../utils/errors";

const FAMILY_PATTERN = /^[A-Za-z0-9][A-Za-z0-9 ]{1,58}$/;
const FONTS_DIR = join(UPLOADS_DIR, "fonts");
const DOWNLOAD_TIMEOUT_MS = 15_000;

export function isValidFontValue(value: unknown): value is string {
  if (typeof value !== "string") return false;
  if ((CURATED_FONT_IDS as readonly string[]).includes(value)) return true;
  return value.startsWith(GOOGLE_PREFIX) && FAMILY_PATTERN.test(value.slice(GOOGLE_PREFIX.length));
}

function slugify(family: string) {
  return family
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-|-$/g, "");
}

function fileUrl(name: string) {
  return `/api/resume/fonts/file/${name}`;
}

export function resolveFontFile(name: string) {
  if (!/^[a-z0-9-]+-(400|700)\.ttf$/.test(name)) return null;
  return join(FONTS_DIR, name);
}

function parseFaces(css: string) {
  const faces: Array<{ weight: number; url: string }> = [];
  for (const block of css.match(/@font-face\s*{[^}]*}/g) ?? []) {
    const weight = block.match(/font-weight:\s*(\d+)/)?.[1];
    const url = block.match(/url\((https:\/\/fonts\.gstatic\.com\/[^)]+?)\)/)?.[1];
    if (weight && url && /\.ttf(\?|$)/.test(url)) faces.push({ weight: Number(weight), url });
  }
  return faces;
}

async function download(url: string): Promise<Response> {
  try {
    const res = await fetch(url, {
      headers: { "User-Agent": "curl/8.0" },
      signal: AbortSignal.timeout(DOWNLOAD_TIMEOUT_MS),
    });
    if (res.status < 500) return res;
  } catch (error) {
    console.error("[Resume] Font download failed:", error);
  }
  throw new AppError(502, "resume.fontDownloadFailed");
}

export async function ensureGoogleFont(family: string): Promise<ResumeGoogleFont> {
  if (!FAMILY_PATTERN.test(family)) throw new ValidationError("resume.invalidFontFamily");
  const slug = slugify(family);
  const regularName = `${slug}-400.ttf`;
  const boldName = `${slug}-700.ttf`;
  const regularPath = join(FONTS_DIR, regularName);
  const boldPath = join(FONTS_DIR, boldName);

  if ((await Bun.file(regularPath).exists()) && (await Bun.file(boldPath).exists())) {
    return { family, regularUrl: fileUrl(regularName), boldUrl: fileUrl(boldName) };
  }

  const cssUrl = `https://fonts.googleapis.com/css2?family=${encodeURIComponent(family).replace(/%20/g, "+")}:wght@400;700`;
  const res = await download(cssUrl);
  if (!res.ok) throw new NotFoundError("resume.fontNotFound");
  const faces = parseFaces(await res.text());
  const regular = faces.find((f) => f.weight === 400);
  const bold = faces.find((f) => f.weight === 700) ?? regular;
  if (!regular || !bold) throw new NotFoundError("resume.fontNotAvailable");

  await mkdir(FONTS_DIR, { recursive: true });
  for (const [face, path] of [
    [regular, regularPath],
    [bold, boldPath],
  ] as const) {
    const fontRes = await download(face.url);
    if (!fontRes.ok) throw new AppError(502, "resume.fontDownloadFailed");
    await Bun.write(path, await fontRes.arrayBuffer());
  }
  return { family, regularUrl: fileUrl(regularName), boldUrl: fileUrl(boldName) };
}
