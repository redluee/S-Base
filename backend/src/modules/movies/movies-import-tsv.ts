import { AppError } from "../../utils/errors";

export class MoviesImportError extends AppError {
  constructor(key: string, details: Record<string, unknown> = {}) {
    super(502, key, details);
    this.name = "MoviesImportError";
  }
}

export const IMDB_DATASETS = [
  "title.ratings",
  "title.basics",
  "title.crew",
  "title.principals",
  "name.basics",
] as const;
export type ImdbDataset = (typeof IMDB_DATASETS)[number];

export type FetchLike = (input: string, init?: RequestInit) => Promise<Response>;
export type DatasetSource = (name: ImdbDataset) => Promise<ReadableStream<Uint8Array>>;

export const TSV_NULL = "\\N";

export function parseTsvValue(value: string): string | null {
  return value === TSV_NULL || value === "" ? null : value;
}

export function parseTsvInt(value: string): number | null {
  const text = parseTsvValue(value);
  if (text === null) return null;
  const parsed = Number(text);
  return Number.isInteger(parsed) ? parsed : null;
}

export function parseTsvList(value: string): string[] {
  const text = parseTsvValue(value);
  return text === null ? [] : text.split(",").filter(Boolean);
}

export function fetchDatasetSource(baseUrl: string, fetcher: FetchLike): DatasetSource {
  const base = baseUrl.replace(/\/+$/, "");
  return async (name) => {
    const response = await fetcher(`${base}/${name}.tsv.gz`);
    if (!response.ok || !response.body) {
      throw new MoviesImportError("movies.importDownloadFailed", { dataset: name, status: response.status });
    }
    return response.body;
  };
}

export async function* tsvLineBatches(gzipped: ReadableStream<Uint8Array>): AsyncGenerator<string[]> {
  const text = gzipped.pipeThrough(new DecompressionStream("gzip")).pipeThrough(new TextDecoderStream());
  const reader = text.getReader();
  let rest = "";
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      const lines = (rest + value).split("\n");
      rest = lines.pop() ?? "";
      if (lines.length > 0) yield lines;
    }
  } finally {
    reader.releaseLock();
  }
  if (rest.length > 0) yield [rest];
}

export async function* tsvRows(gzipped: ReadableStream<Uint8Array>): AsyncGenerator<string[]> {
  for await (const lines of tsvLineBatches(gzipped)) {
    for (const line of lines) {
      const clean = line.endsWith("\r") ? line.slice(0, -1) : line;
      if (clean.length > 0) yield clean.split("\t");
    }
  }
}

export interface ReadDatasetOptions {
  required: string[];
  onRow: (fields: string[], columns: number[]) => void;
  keepLine?: (line: string) => boolean;
  onProgress?: (lines: number) => void;
  progressEvery?: number;
}

export function firstField(line: string): string {
  const tab = line.indexOf("\t");
  return tab < 0 ? line : line.slice(0, tab);
}

export async function readDataset(stream: ReadableStream<Uint8Array>, options: ReadDatasetOptions): Promise<number> {
  const { required, onRow, keepLine, onProgress } = options;
  const progressEvery = options.progressEvery ?? 1_000_000;
  let columns: number[] | null = null;
  let lines = 0;
  for await (const batch of tsvLineBatches(stream)) {
    for (const raw of batch) {
      if (raw.length === 0) continue;
      lines++;
      if (onProgress && lines % progressEvery === 0) onProgress(lines);
      const line = raw.endsWith("\r") ? raw.slice(0, -1) : raw;
      if (!columns) {
        const header = line.split("\t");
        columns = required.map((name) => {
          const index = header.indexOf(name);
          if (index < 0) throw new MoviesImportError("movies.importColumnMissing", { column: name });
          return index;
        });
        continue;
      }
      if (keepLine && !keepLine(line)) continue;
      onRow(line.split("\t"), columns);
    }
  }
  return Math.max(0, lines - 1);
}
