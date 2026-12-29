import type { Viewport } from "next";
import { ModuleShell } from "@/components/module-shell";
import { PhotosNav } from "./shared/photos-nav";
import { ToastHost } from "./shared/toast-host";
import { UploadHost } from "./upload/upload-host";

export const viewport: Viewport = {
  themeColor: "#000000",
  colorScheme: "dark",
  viewportFit: "cover",
};

export default function PhotosLayout({ children }: { children: React.ReactNode }) {
  return (
    <ModuleShell module="photos" subnav={<PhotosNav />}>
      <div className="mx-auto w-full max-w-[1240px] px-4 pt-2 pb-[calc(96px+env(safe-area-inset-bottom))] lg:px-8">
        {children}
      </div>
      <UploadHost />
      <ToastHost />
    </ModuleShell>
  );
}
