import { lookup as dnsLookup } from "node:dns/promises";
import { isIP } from "node:net";
import { AppError } from "../../utils/errors";
import { isPublicAddress } from "./link-address";

export const PREVIEW_FAILED = "lists.previewFailed";
export const PREVIEW_TIMEOUT_MS = 8000;
export const PREVIEW_MAX_REDIRECTS = 5;
export const PREVIEW_MAX_HTML_BYTES = 3 * 1024 * 1024;
export const PREVIEW_MAX_IMAGE_BYTES = 8 * 1024 * 1024;
export const PREVIEW_USER_AGENT = "Mozilla/5.0 (compatible; LinkPreview/1.0)";

export const IMAGE_TYPES: Record<string, string> = {
  "image/jpeg": "jpg",
  "image/png": "png",
  "image/webp": "webp",
  "image/gif": "gif",
  "image/avif": "avif",
  "image/bmp": "bmp",
};

export interface PreviewDeps {
  fetch: (url: string, init: RequestInit, addresses: string[]) => Promise<Response>;
  lookup: (host: string) => Promise<string[]>;
}

export async function fetchFromAddress(
  href: string,
  init: RequestInit,
  addresses: string[],
  tls: BunFetchRequestInit["tls"] = {},
): Promise<Response> {
  const url = new URL(href);
  const headers = { ...init.headers, Host: url.host };
  const name = url.hostname.replace(/^\[|\]$/g, "");
  const secure = isIP(name) ? tls : { ...tls, serverName: name };
  const ipv4First = [...addresses].sort((a, b) => isIP(a) - isIP(b));
  let failure: unknown = new AppError(502, PREVIEW_FAILED);
  for (const address of ipv4First) {
    url.hostname = isIP(address) === 6 ? `[${address}]` : address;
    try {
      return await fetch(url.href, { ...init, headers, tls: secure });
    } catch (error) {
      if (init.signal?.aborted) throw error;
      failure = error;
    }
  }
  throw failure;
}

export const defaultPreviewDeps: PreviewDeps = {
  fetch: (url, init, addresses) => fetchFromAddress(url, init, addresses),
  lookup: async (host) => (await dnsLookup(host, { all: true })).map((entry) => entry.address),
};

export type FetchKind = "html" | "image";

export interface FetchedPage {
  url: string;
  contentType: string;
  body: Uint8Array;
}

const REDIRECT_STATUSES = new Set([301, 302, 303, 307, 308]);

function fail(): never {
  throw new AppError(502, PREVIEW_FAILED);
}

async function publicAddresses(url: URL, deps: PreviewDeps): Promise<string[]> {
  const host = url.hostname.startsWith("[") ? url.hostname.slice(1, -1) : url.hostname;
  if (!host) fail();
  const addresses = isIP(host) ? [host] : await deps.lookup(host);
  if (addresses.length === 0 || !addresses.every(isPublicAddress)) fail();
  return addresses;
}

function parseTarget(value: string): URL {
  let url: URL;
  try {
    url = new URL(value);
  } catch {
    return fail();
  }
  if (url.protocol !== "http:" && url.protocol !== "https:") fail();
  if (url.username || url.password) fail();
  if (url.port !== "" && url.port !== "80" && url.port !== "443") fail();
  return url;
}

function typeAllowed(kind: FetchKind, contentType: string): boolean {
  const type = contentType.split(";")[0].trim().toLowerCase();
  if (kind === "html") return type === "text/html" || type === "application/xhtml+xml";
  return type in IMAGE_TYPES;
}

async function readLimited(response: Response, maxBytes: number): Promise<Uint8Array> {
  const declared = Number(response.headers.get("content-length"));
  if (Number.isFinite(declared) && declared > maxBytes) fail();
  const reader = response.body?.getReader();
  if (!reader) return new Uint8Array();
  const chunks: Uint8Array[] = [];
  let total = 0;
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    total += value.byteLength;
    if (total > maxBytes) {
      await reader.cancel();
      fail();
    }
    chunks.push(value);
  }
  const body = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    body.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return body;
}

async function guardedGetWithin(start: string, kind: FetchKind, deps: PreviewDeps, signal: AbortSignal) {
  let current = start;
  for (let hop = 0; hop <= PREVIEW_MAX_REDIRECTS; hop++) {
    const url = parseTarget(current);
    const addresses = await publicAddresses(url, deps);
    const init: RequestInit = {
      method: "GET",
      redirect: "manual",
      credentials: "omit",
      signal,
      headers: {
        "User-Agent": PREVIEW_USER_AGENT,
        Accept: kind === "html" ? "text/html,application/xhtml+xml" : "image/*",
      },
    };
    const response = await deps.fetch(url.href, init, addresses);
    if (REDIRECT_STATUSES.has(response.status)) {
      const location = response.headers.get("location");
      if (!location) fail();
      try {
        current = new URL(location, url).href;
      } catch {
        return fail();
      }
      await response.body?.cancel();
      continue;
    }
    if (!response.ok) fail();
    const contentType = response.headers.get("content-type") ?? "";
    if (!typeAllowed(kind, contentType)) fail();
    const body = await readLimited(response, kind === "html" ? PREVIEW_MAX_HTML_BYTES : PREVIEW_MAX_IMAGE_BYTES);
    return { url: url.href, contentType: contentType.split(";")[0].trim().toLowerCase(), body };
  }
  return fail();
}

export async function guardedGet(
  start: string,
  kind: FetchKind,
  deps: PreviewDeps = defaultPreviewDeps,
  timeoutMs = PREVIEW_TIMEOUT_MS,
): Promise<FetchedPage> {
  const signal = AbortSignal.timeout(timeoutMs);
  const aborted = new Promise<never>((_, reject) => {
    signal.addEventListener("abort", () => reject(new AppError(502, PREVIEW_FAILED)), { once: true });
  });
  aborted.catch(() => undefined);
  try {
    return await Promise.race([guardedGetWithin(start, kind, deps, signal), aborted]);
  } catch (error) {
    if (error instanceof AppError) throw error;
    return fail();
  }
}
