/**
 * What the browser itself does not have: decoders that scanners use for black and white pages, and the two fonts
 * for marks and arrows that a PDF may leave out. For the other standard fonts pdf.js takes one of the system.
 */
const FILES: Record<string, URL | undefined> = {
  "jbig2.wasm": new URL("pdfjs-dist/wasm/jbig2.wasm", import.meta.url),
  "openjpeg.wasm": new URL("pdfjs-dist/wasm/openjpeg.wasm", import.meta.url),
  "qcms_bg.wasm": new URL("pdfjs-dist/wasm/qcms_bg.wasm", import.meta.url),
  "FoxitDingbats.pfb": new URL("pdfjs-dist/standard_fonts/FoxitDingbats.pfb", import.meta.url),
  "FoxitSymbol.pfb": new URL("pdfjs-dist/standard_fonts/FoxitSymbol.pfb", import.meta.url),
};

export class PdfFiles {
  async fetch({ filename }: { filename: string }): Promise<Uint8Array> {
    const file = FILES[filename];
    if (!file) throw new Error(`${filename}: not included`);
    const response = await fetch(file);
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
  return pdfjs.getDocument({ ...from, BinaryDataFactory: PdfFiles }).promise;
}
