import { parseByteRange } from "./byte-range";

const MIME_TYPES: Record<string, string> = {
  jpg: "image/jpeg",
  jpeg: "image/jpeg",
  png: "image/png",
  webp: "image/webp",
  gif: "image/gif",
  heic: "image/heic",
  heif: "image/heif",
  avif: "image/avif",
  bmp: "image/bmp",
  tif: "image/tiff",
  tiff: "image/tiff",
  dng: "image/x-adobe-dng",
  mp4: "video/mp4",
  mov: "video/quicktime",
  m4v: "video/x-m4v",
  webm: "video/webm",
  mkv: "video/x-matroska",
  "3gp": "video/3gpp",
  avi: "video/x-msvideo",
};

const ALWAYS_ATTACHED = ["heic", "heif", "dng", "tif", "tiff"];

const encodeName = (name: string) =>
  encodeURIComponent(name.toWellFormed()).replace(/['()*]/g, (c) => `%${c.charCodeAt(0).toString(16).toUpperCase()}`);

export function contentDisposition(type: "inline" | "attachment", name: string): string {
  const fallback = name.replace(/[^\x20-\x7e]|["\\]/g, "_");
  return `${type}; filename="${fallback}"; filename*=UTF-8''${encodeName(name)}`;
}

const matchesEtag = (header: string | null, etag: string) =>
  !!header && header.split(",").some((entry) => ["*", etag].includes(entry.trim().replace(/^W\//, "")));

export function fileResponse(
  file: Bun.BunFile,
  request: Request,
  options: { name: string; download: boolean; cacheControl: string },
): Response {
  const ext = options.name.slice(options.name.lastIndexOf(".") + 1).toLowerCase();
  const attached = options.download || ALWAYS_ATTACHED.includes(ext);
  const etag = `"${file.size.toString(16)}-${Math.floor(file.lastModified).toString(16)}"`;
  const headers: Record<string, string> = {
    "Accept-Ranges": "bytes",
    "Cache-Control": options.cacheControl,
    "Content-Disposition": contentDisposition(attached ? "attachment" : "inline", options.name),
    "Content-Type": MIME_TYPES[ext] ?? "application/octet-stream",
    ETag: etag,
    "X-Content-Type-Options": "nosniff",
  };
  if (matchesEtag(request.headers.get("if-none-match"), etag)) return new Response(null, { status: 304, headers });
  const ifRange = request.headers.get("if-range");
  const range = parseByteRange(ifRange && ifRange !== etag ? null : request.headers.get("range"), file.size);
  if (range === "unsatisfiable") {
    return new Response(null, { status: 416, headers: { ...headers, "Content-Range": `bytes */${file.size}` } });
  }
  const { start, end } = range ?? { start: 0, end: file.size - 1 };
  headers["Content-Length"] = String(end - start + 1);
  if (range) headers["Content-Range"] = `bytes ${start}-${end}/${file.size}`;
  return new Response(range ? file.slice(start, end + 1) : file, { status: range ? 206 : 200, headers });
}
