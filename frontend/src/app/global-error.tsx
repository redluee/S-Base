"use client";

import "./globals.css";
import type { Scheme } from "@backend/shared/appearance";
import { PageError, type PageErrorProps } from "@/components/page-error";
import { LIGHT_QUERY, THEME_COOKIE } from "@/lib/theme";

/** The layout that knows the user is what failed, so this page goes by the theme last used on this device. */
function rememberedScheme(): Scheme {
  if (typeof document === "undefined") return "dark";
  const remembered = new RegExp(`(?:^|; )${THEME_COOKIE}=(\\w+)`).exec(document.cookie)?.[1];
  if (remembered === "system") return window.matchMedia(LIGHT_QUERY).matches ? "light" : "dark";
  return remembered === "light" ? "light" : "dark";
}

export default function GlobalError(props: PageErrorProps) {
  return (
    <html lang="nl" data-theme={rememberedScheme()} className="h-full bg-background antialiased" suppressHydrationWarning>
      <body className="flex min-h-full flex-col">
        <PageError {...props} />
      </body>
    </html>
  );
}
