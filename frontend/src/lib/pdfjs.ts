/** What the browser itself can not decode. Scanners use these for black and white pages. */
const DECODERS: Record<string, URL> = {
  "jbig2.wasm": new URL("pdfjs-dist/wasm/jbig2.wasm", import.meta.url),
  "openjpeg.wasm": new URL("pdfjs-dist/wasm/openjpeg.wasm", import.meta.url),
  "qcms_bg.wasm": new URL("pdfjs-dist/wasm/qcms_bg.wasm", import.meta.url),
};

class DecoderFiles {
  async fetch({ filename }: { filename: string }): Promise<Uint8Array> {
    const response = await fetch(DECODERS[filename]);
    if (!response.ok) throw new Error(`${filename}: ${response.status}`);
    return new Uint8Array(await response.arrayBuffer());
  }
}

/** Loads pdf.js the first time a PDF is drawn on the page. */
export async function loadPdfjs() {
  const pdfjs = await import("pdfjs-dist");
  if (!pdfjs.GlobalWorkerOptions.workerSrc) {
    pdfjs.GlobalWorkerOptions.workerSrc = new URL("pdfjs-dist/build/pdf.worker.min.mjs", import.meta.url).toString();
  }
  return pdfjs;
}

/** Opens a PDF from its address or its contents, scans included. */
export async function openPdf(source: string | Blob) {
  const pdfjs = await loadPdfjs();
  const from = typeof source === "string" ? { url: source } : { data: new Uint8Array(await source.arrayBuffer()) };
  return pdfjs.getDocument({ ...from, BinaryDataFactory: DecoderFiles }).promise;
}
