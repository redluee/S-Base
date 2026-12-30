import type { Metadata, Viewport } from "next";
import "./globals.css";
import { ModuleTransitionProvider } from "@/components/module-transition-provider";
import { OfflineSyncProvider } from "@/app/workouts/offline-sync-provider";
import { NavigationProgress } from "@/components/navigation-progress";
import { ViewportGuard } from "@/components/viewport-guard";
import { RefreshOnBack } from "@/components/refresh-on-back";

export const metadata: Metadata = {
  title: "S-Base",
  description: "Multi-app platform voor persoonlijk gebruik en ontwikkeling",
};

export const viewport: Viewport = {
  themeColor: "#000000",
  colorScheme: "dark",
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="nl" className="dark h-full bg-background antialiased" suppressHydrationWarning>
      <head>
        <link rel="manifest" href="/manifest.webmanifest" crossOrigin="use-credentials" />
        <link rel="preload" href="/fonts/space-grotesk.woff2" as="font" type="font/woff2" crossOrigin="anonymous" />
        <link rel="preload" href="/fonts/epilogue.woff2" as="font" type="font/woff2" crossOrigin="anonymous" />
      </head>
      <body className="min-h-full flex flex-col">
        <NavigationProgress />
        <RefreshOnBack />
        <ViewportGuard />
        <OfflineSyncProvider />
        <ModuleTransitionProvider>{children}</ModuleTransitionProvider>
      </body>
    </html>
  );
}
