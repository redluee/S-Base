import { decodeVector, normalize } from "./photos-vectors";

export type EmbedText = (text: string) => Promise<Float32Array | null>;

const TIMEOUT_MS = 15_000;
const CACHE_SIZE = 200;

export function workerEmbedder(
  url = process.env.PHOTOS_WORKER_URL || "http://127.0.0.1:3003",
  request: typeof fetch = fetch,
): EmbedText {
  const cache = new Map<string, Float32Array>();
  return async (text) => {
    const cached = cache.get(text);
    if (cached) {
      cache.delete(text);
      cache.set(text, cached);
      return cached;
    }
    try {
      const response = await request(`${url}/embed-text`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ text }),
        signal: AbortSignal.timeout(TIMEOUT_MS),
      });
      if (!response.ok) return null;
      const { embedding } = (await response.json()) as { embedding?: string | number[] };
      let vector: Float32Array | null = null;
      if (typeof embedding === "string") vector = decodeVector(embedding);
      else if (Array.isArray(embedding)) vector = normalize(new Float32Array(embedding));
      if (!vector) return null;
      cache.set(text, vector);
      if (cache.size > CACHE_SIZE) cache.delete(cache.keys().next().value ?? "");
      return vector;
    } catch {
      return null;
    }
  };
}
