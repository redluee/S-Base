"use client";

import { useState } from "react";
import Image from "next/image";
import { Camera, Check, Loader2, Sparkles, X } from "lucide-react";
import type { WineScan } from "@backend/types/recipes";
import { Button } from "@/components/ui/button";
import { InlineAlert } from "@/components/ui/inline-alert";
import { Label } from "@/components/ui/label";
import { api, apiErrorMessage } from "@/lib/api";
import { compressImage } from "@/lib/image";
import { t } from "@/lib/lang";
import { useWineScan } from "./use-wine-scan";

interface Props {
  imageUrl: string | null;
  scanOnUpload: boolean;
  onImageUrl: (url: string | null) => void;
  onUploading: (uploading: boolean) => void;
  onScan: (scan: WineScan) => void;
}

type UploadStage = "idle" | "optimizing" | "uploading";

export function WinePhotoField({ imageUrl, scanOnUpload, onImageUrl, onUploading, onScan }: Props) {
  const [stage, setStage] = useState<UploadStage>("idle");
  const [progress, setProgress] = useState(0);
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);
  const [uploadError, setUploadError] = useState<string | null>(null);
  const { status, error: scanError, scan, reset } = useWineScan(onScan);
  const shownUrl = previewUrl ?? imageUrl;

  const upload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;

    const tempUrl = URL.createObjectURL(file);
    reset();
    onUploading(true);
    setUploadError(null);
    setProgress(0);
    setStage("optimizing");
    setPreviewUrl(tempUrl);
    try {
      const compressed = await compressImage(file);
      setStage("uploading");
      const { filePath } = await api.wines.uploadPhoto(compressed, file.name, setProgress);
      onImageUrl(filePath);
      if (scanOnUpload) void scan(filePath);
    } catch (err) {
      setUploadError(apiErrorMessage(err, "Failed to upload photo"));
    } finally {
      URL.revokeObjectURL(tempUrl);
      setPreviewUrl(null);
      setStage("idle");
      onUploading(false);
    }
  };

  const remove = () => {
    reset();
    onImageUrl(null);
  };

  return (
    <div className="space-y-2">
      <Label htmlFor="wine-photo" className="text-foreground font-medium">
        {t("Label photo")} <span className="text-muted-foreground font-normal">({t("optional")})</span>
      </Label>

      {shownUrl ? (
        <div className="relative w-full h-48 rounded-xl overflow-hidden bg-black/40 border border-border">
          <Image src={shownUrl} alt={t("Label photo")} fill unoptimized className="object-contain p-2" />
          {stage !== "idle" ? (
            <div className="absolute inset-0 bg-background/80 flex flex-col items-center justify-center p-4 gap-3">
              <Loader2 className="size-7 text-brand animate-spin" />
              <p className="text-xs font-semibold text-foreground">
                {stage === "optimizing" ? t("Optimizing photo...") : `${t("Uploading photo...")} ${progress}%`}
              </p>
              <div className="w-44 sm:w-56 h-2 bg-muted rounded-full overflow-hidden ring-1 ring-foreground/10">
                <div
                  className="h-full bg-brand transition-all duration-200 ease-out"
                  style={{ width: `${stage === "optimizing" ? 15 : progress}%` }}
                />
              </div>
            </div>
          ) : (
            <button
              type="button"
              onClick={remove}
              aria-label={t("Delete photo")}
              className="absolute top-1 right-1 flex size-11 items-center justify-center rounded-full bg-black/70 text-white hover:bg-black transition-colors focus-visible:outline-2 focus-visible:outline-brand"
            >
              <X className="size-4" aria-hidden="true" />
            </button>
          )}
        </div>
      ) : (
        <label className="flex flex-col items-center justify-center gap-2 w-full h-32 px-4 rounded-xl border-2 border-dashed border-border hover:border-brand/50 focus-within:border-brand bg-background/50 hover:bg-muted/50 cursor-pointer transition-colors text-center">
          <Camera className="size-7 text-muted-foreground" aria-hidden="true" />
          <span className="text-sm text-foreground">{t("Upload photo")}</span>
          {scanOnUpload && (
            <span className="text-xs text-muted-foreground">{t("The AI reads the label and fills in the form.")}</span>
          )}
          <input id="wine-photo" type="file" accept="image/*" onChange={upload} className="sr-only" />
        </label>
      )}

      <InlineAlert>{uploadError ?? scanError}</InlineAlert>

      {imageUrl && stage === "idle" && (
        <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
          <Button
            type="button"
            variant="outline"
            onClick={() => void scan(imageUrl)}
            disabled={status === "scanning"}
            className="h-11 sm:h-9"
          >
            {status === "scanning" ? (
              <Loader2 className="size-4 animate-spin" />
            ) : (
              <Sparkles className="size-4 text-brand" />
            )}
            {status === "scanning" ? t("Reading label…") : status === "done" ? t("Read again") : t("Fill in from photo")}
          </Button>
          <p role="status" className="flex items-center gap-1.5 text-xs text-muted-foreground">
            {status === "done" && (
              <>
                <Check className="size-4 shrink-0 text-brand" aria-hidden="true" />
                {t("Label read. Check the fields before saving.")}
              </>
            )}
          </p>
        </div>
      )}
    </div>
  );
}
