"use client";

import "./globals.css";
import { PageError, type PageErrorProps } from "@/components/page-error";

export default function GlobalError(props: PageErrorProps) {
  return (
    <html lang="nl" className="dark h-full bg-background antialiased">
      <body className="flex min-h-full flex-col">
        <PageError {...props} />
      </body>
    </html>
  );
}
