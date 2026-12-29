"use client";

import type { PDFDocumentProxy } from "pdfjs-dist";
import { useEffect, useRef, useState } from "react";
import { t } from "@/lib/lang";
import { loadPdfjs } from "@/lib/pdfjs";
import { cn } from "@/lib/utils";

/** Draws a PDF as pages under each other. A frame shows only the first page on an iPhone and nothing on Android. */
export function PdfView({ source, label, className }: { source: string | Blob | null; label: string; className?: string }) {
  const wrap = useRef<HTMLDivElement>(null);
  const pages = useRef<HTMLDivElement>(null);
  const [pdf, setPdf] = useState<PDFDocumentProxy | null>(null);
  const [width, setWidth] = useState(0);
  const [state, setState] = useState<"loading" | "ready" | "failed">("loading");

  useEffect(() => {
    if (!wrap.current) return;
    const observer = new ResizeObserver(([entry]) => setWidth(Math.floor(entry.contentRect.width)));
    observer.observe(wrap.current);
    return () => observer.disconnect();
  }, []);

  useEffect(() => {
    if (!source) return;
    let current = true;
    let opened: PDFDocumentProxy | null = null;
    async function open(from: string | Blob) {
      const pdfjs = await loadPdfjs();
      const data = typeof from === "string" ? { url: from } : { data: new Uint8Array(await from.arrayBuffer()) };
      opened = await pdfjs.getDocument(data).promise;
      if (current) setPdf(opened);
      else void opened.loadingTask.destroy();
    }
    open(source).catch(() => {
      if (current) setState("failed");
    });
    return () => {
      current = false;
      void opened?.loadingTask.destroy();
    };
  }, [source]);

  useEffect(() => {
    if (!pdf || !width) return;
    let current = true;
    async function draw(from: PDFDocumentProxy) {
      const drawn: HTMLCanvasElement[] = [];
      for (let number = 1; number <= from.numPages; number++) {
        const page = await from.getPage(number);
        const scale = (width / page.getViewport({ scale: 1 }).width) * (window.devicePixelRatio || 1);
        const viewport = page.getViewport({ scale });
        const canvas = document.createElement("canvas");
        canvas.width = Math.floor(viewport.width);
        canvas.height = Math.floor(viewport.height);
        canvas.className = "block h-auto w-full rounded-md bg-white";
        await page.render({ canvas, viewport }).promise;
        if (!current) return;
        drawn.push(canvas);
      }
      pages.current?.replaceChildren(...drawn);
      setState("ready");
    }
    draw(pdf).catch(() => {
      if (current) setState("failed");
    });
    return () => {
      current = false;
    };
  }, [pdf, width]);

  return (
    <div ref={wrap} className={cn("w-full", className)}>
      {/* Can hold the focus, so the arrow keys scroll through the pages. */}
      <div
        ref={pages}
        role="img"
        aria-label={label}
        tabIndex={state === "ready" ? 0 : undefined}
        className="space-y-3 rounded-md outline-none focus-visible:ring-2 focus-visible:ring-brand"
      />
      {state !== "ready" && (
        <p role="status" className="flex min-h-48 items-center justify-center rounded-md bg-secondary/40 px-4 text-center text-sm text-muted-foreground">
          {t(state === "failed" ? "cashflow.pdfViewFailed" : "cashflow.pdfViewLoading")}
        </p>
      )}
    </div>
  );
}
