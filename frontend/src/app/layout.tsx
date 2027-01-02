import type { Metadata, Viewport } from "next";
import "./globals.css";
import { ModuleTransitionProvider } from "@/components/module-transition-provider";
import { OfflineSyncProvider } from "@/app/workouts/offline-sync-provider";
import { NavigationProgress } from "@/components/navigation-progress";
import { ViewportGuard } from "@/components/viewport-guard";
import { RefreshOnBack } from "@/components/refresh-on-back";
import { AppearanceProvider } from "@/components/appearance";
import { getAppearance } from "@/lib/server-api";
import { initialScheme, LIGHT_QUERY, PAGE_COLOR, THEME_SCRIPT } from "@/lib/theme";

export const metadata: Metadata = {
  title: "S-Base",
  description: "Multi-app platform voor persoonlijk gebruik en ontwikkeling",
};

export async function generateViewport(): Promise<Viewport> {
  const { theme } = await getAppearance();
  if (theme !== "system") return { themeColor: PAGE_COLOR[theme] };
  return {
    themeColor: [
      { media: LIGHT_QUERY, color: PAGE_COLOR.light },
      { media: "(prefers-color-scheme: dark)", color: PAGE_COLOR.dark },
    ],
  };
}

export default async function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  const appearance = await getAppearance();
  return (
    <html
      lang="nl"
      data-theme={initialScheme(appearance.theme)}
      data-theme-choice={appearance.theme}
      className="h-full bg-background antialiased"
      suppressHydrationWarning
    >
      <head>
        <script dangerouslySetInnerHTML={{ __html: THEME_SCRIPT }} />
        <link rel="manifest" href="/manifest.webmanifest" crossOrigin="use-credentials" />
        <link rel="preload" href="/fonts/space-grotesk.woff2" as="font" type="font/woff2" crossOrigin="anonymous" />
        <link rel="preload" href="/fonts/epilogue.woff2" as="font" type="font/woff2" crossOrigin="anonymous" />
      </head>
      <body className="min-h-full flex flex-col">
        <AppearanceProvider initial={appearance}>
          <NavigationProgress />
          <RefreshOnBack />
          <ViewportGuard />
          <OfflineSyncProvider />
          <ModuleTransitionProvider>{children}</ModuleTransitionProvider>
        </AppearanceProvider>
      </body>
    </html>
  );
}
