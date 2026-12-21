export const RETURN_TO_HEADER = "x-return-to";

export function safeNext(value: string | string[] | null | undefined): string | null {
  const raw = Array.isArray(value) ? value[0] : value;
  if (!raw || raw.length > 2000) return null;
  if (!raw.startsWith("/") || raw.startsWith("//") || raw.includes("\\") || /[\u0000-\u001f\u007f]/.test(raw)) return null;
  if (raw === "/" || raw.startsWith("/?")) return null;
  return raw;
}

export function loginPath(returnTo: string | null | undefined): string {
  const next = safeNext(returnTo);
  return next ? `/?next=${encodeURIComponent(next)}` : "/";
}

export function postLoginTarget(next: string | string[] | null | undefined): string {
  return safeNext(next) ?? "/dashboard";
}
