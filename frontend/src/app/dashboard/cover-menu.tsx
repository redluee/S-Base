"use client";

import { Popover } from "@base-ui/react/popover";
import { ImageIcon, RotateCcw, Upload } from "lucide-react";
import { type ChangeEvent, useState } from "react";
import { InlineAlert } from "@/components/ui/inline-alert";
import { compressImage } from "@/lib/image";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { type CoverSettings, DEFAULT_COVER, DEFAULT_COVER_IMAGE, NO_COVER_IMAGE } from "./cover-settings";
import { headerControl } from "./header-control";

function readAsDataUrl(file: Blob): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result));
    reader.onerror = () => reject(reader.error);
    reader.readAsDataURL(file);
  });
}

function Slider({ label, value, max, unit, onChange }: { label: string; value: number; max: number; unit: string; onChange: (value: number) => void }) {
  return (
    <label className="block">
      <span className="flex justify-between text-[0.8125rem]">
        <span className="text-muted-foreground">{label}</span>
        <span className="font-medium tabular-nums">{value}{unit}</span>
      </span>
      <input type="range" min={0} max={max} value={value} onChange={(event) => onChange(Number(event.target.value))} className="h-11 w-full cursor-pointer accent-brand" />
    </label>
  );
}

export function CoverMenu({ cover, saved, onChange }: { cover: CoverSettings; saved: boolean; onChange: (cover: CoverSettings) => void }) {
  const [failed, setFailed] = useState(false);
  const custom = cover.image !== DEFAULT_COVER_IMAGE && cover.image !== NO_COVER_IMAGE;

  async function upload(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0];
    event.target.value = "";
    if (!file) return;
    setFailed(false);
    try {
      onChange({ ...cover, image: await readAsDataUrl(await compressImage(file)) });
    } catch {
      setFailed(true);
    }
  }

  const option = (active: boolean) =>
    cn(
      "flex min-h-11 cursor-pointer items-center justify-center gap-1.5 rounded-lg px-2 text-[0.8125rem] font-medium transition-colors",
      "outline-none focus-visible:ring-2 focus-visible:ring-brand has-focus-visible:ring-2 has-focus-visible:ring-brand",
      active ? "bg-foreground text-background" : "bg-white/[0.07] text-foreground hover:bg-white/[0.12]",
    );

  return (
    <Popover.Root>
      <Popover.Trigger aria-label={t("dashboard.cover.settings")} className={cn(headerControl, "w-11 justify-center")}>
        <ImageIcon className="size-4.5" aria-hidden="true" />
      </Popover.Trigger>
      <Popover.Portal>
        <Popover.Positioner sideOffset={8} align="end" collisionPadding={16} className="z-50">
          <Popover.Popup className="w-80 max-w-[calc(100vw-2rem)] rounded-2xl bg-popover p-4 text-popover-foreground shadow-2xl ring-1 ring-foreground/10 outline-none duration-150 data-open:animate-in data-open:fade-in data-open:zoom-in-95">
            <div className="mb-3 flex items-center justify-between">
              <Popover.Title className="text-sm font-semibold">{t("dashboard.cover.title")}</Popover.Title>
              <button
                type="button"
                onClick={() => onChange(DEFAULT_COVER)}
                className="-m-2 flex min-h-11 cursor-pointer items-center gap-1.5 rounded-lg px-2 text-xs text-muted-foreground transition-colors outline-none hover:text-foreground focus-visible:ring-2 focus-visible:ring-brand"
              >
                <RotateCcw className="size-3.5" aria-hidden="true" />
                {t("dashboard.cover.reset")}
              </button>
            </div>
            <div role="group" aria-label={t("dashboard.cover.photo")} className="mb-3 grid grid-cols-3 gap-2">
              <button type="button" aria-pressed={cover.image === DEFAULT_COVER_IMAGE} onClick={() => onChange({ ...cover, image: DEFAULT_COVER_IMAGE })} className={option(cover.image === DEFAULT_COVER_IMAGE)}>
                {t("dashboard.cover.default")}
              </button>
              <button type="button" aria-pressed={cover.image === NO_COVER_IMAGE} onClick={() => onChange({ ...cover, image: NO_COVER_IMAGE })} className={option(cover.image === NO_COVER_IMAGE)}>
                {t("dashboard.cover.none")}
              </button>
              <label className={option(custom)}>
                <Upload className="size-3.5" aria-hidden="true" />
                {t("dashboard.cover.upload")}
                <input type="file" accept="image/*" onChange={upload} className="sr-only" />
              </label>
            </div>
            {failed && <InlineAlert className="mb-3">{t("dashboard.cover.uploadFailed")}</InlineAlert>}
            {!saved && <InlineAlert className="mb-3">{t("dashboard.cover.notSaved")}</InlineAlert>}
            {cover.image !== NO_COVER_IMAGE && (
              <>
                <Slider label={t("dashboard.cover.blur")} value={cover.blur} max={50} unit="px" onChange={(blur) => onChange({ ...cover, blur })} />
                <Slider label={t("dashboard.cover.brightness")} value={cover.brightness} max={100} unit="%" onChange={(brightness) => onChange({ ...cover, brightness })} />
              </>
            )}
          </Popover.Popup>
        </Popover.Positioner>
      </Popover.Portal>
    </Popover.Root>
  );
}
