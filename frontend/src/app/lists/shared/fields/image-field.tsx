"use client";

import { useRef } from "react";
import { ImagePlus, LoaderCircle, Trash2 } from "lucide-react";
import { t } from "@/lib/lang";
import { compressImage } from "@/lib/image";
import { cn } from "@/lib/utils";
import { useLists } from "../../lists-context";
import { Photo } from "./photo";

interface ImageFieldProps {
  id: string;
  imageUrl: string | null;
  label: string;
  className?: string;
}

const button =
  "flex min-h-11 items-center gap-2 rounded-full bg-foreground/[0.06] px-4 text-sm text-foreground ring-1 ring-foreground/10 transition-[background-color,scale] duration-150 hover:bg-foreground/10 active:scale-[0.97] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand disabled:opacity-40";

export function ImageField({ id, imageUrl, label, className }: ImageFieldProps) {
  const { actions, busy, offline } = useLists();
  const input = useRef<HTMLInputElement>(null);
  const loading = busy.has(id);

  const pick = async (file: File | undefined) => {
    if (!file) return;
    await actions.uploadImage(id, await compressImage(file));
  };

  return (
    <div className={cn("flex flex-col gap-2", className)}>
      {imageUrl && <Photo url={imageUrl} label={label} className="aspect-[16/10] w-full rounded-xl" />}
      <div className="flex flex-wrap items-center gap-2">
        <button type="button" className={button} disabled={loading || offline} onClick={() => input.current?.click()}>
          {loading ? <LoaderCircle className="size-4 animate-spin" aria-hidden="true" /> : <ImagePlus className="size-4" aria-hidden="true" />}
          {t(imageUrl ? "lists.image.replace" : "lists.image.add")}
        </button>
        {imageUrl && (
          <button
            type="button"
            className={cn(button, "text-muted-foreground hover:text-red-400")}
            disabled={loading || offline}
            onClick={() => void actions.removeImage(id)}
          >
            <Trash2 className="size-4" aria-hidden="true" />
            {t("lists.image.remove")}
          </button>
        )}
        {offline && <span className="text-xs text-muted-foreground">{t("lists.needsConnection")}</span>}
      </div>
      <input
        ref={input}
        type="file"
        accept="image/*"
        className="sr-only"
        tabIndex={-1}
        aria-label={t("lists.image.add")}
        onChange={(e) => {
          const file = e.target.files?.[0];
          e.target.value = "";
          void pick(file);
        }}
      />
    </div>
  );
}
