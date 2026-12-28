import type { PhotoStatus } from "@backend/types/photos";
import type { PhotoJobStatus, PhotoJobType } from "@backend/shared/photos";

export function pairingUri(server: string, code: string): string {
  return `sbasefoto://pair?url=${encodeURIComponent(server)}&code=${code}`;
}

/** A typed address as the app needs it: an origin. Bare IP addresses are reached over http. */
export function normalizeServerAddress(input: string): string | null {
  const text = input.trim();
  if (!text) return null;
  const withScheme = /^https?:\/\//i.test(text) ? text : `${/^(\d{1,3}\.){3}\d{1,3}(:\d+)?(\/|$)/.test(text) ? "http" : "https"}://${text}`;
  try {
    return new URL(withScheme).origin;
  } catch {
    return null;
  }
}

/** Time left as m:ss, never negative. */
export function countdown(expiresAt: string, now: number): string {
  const seconds = Math.max(0, Math.ceil((Date.parse(expiresAt) - now) / 1000));
  return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, "0")}`;
}

export function formatBytes(bytes: number): string {
  const units = ["B", "kB", "MB", "GB", "TB"];
  const exponent = bytes > 0 ? Math.min(units.length - 1, Math.floor(Math.log10(bytes) / 3)) : 0;
  const value = bytes / 1000 ** exponent;
  return `${value.toLocaleString("nl-NL", { maximumFractionDigits: value < 10 ? 1 : 0 })} ${units[exponent]}`;
}

export function jobCount(status: PhotoStatus, states: PhotoJobStatus[], types?: PhotoJobType[]): number {
  return status.jobs
    .filter((job) => states.includes(job.status) && (!types || types.includes(job.type)))
    .reduce((sum, job) => sum + job.count, 0);
}
