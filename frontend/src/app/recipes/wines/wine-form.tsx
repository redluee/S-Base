"use client";

import { useRef, useState } from "react";
import { useRouter } from "next/navigation";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { Label } from "@/components/ui/label";
import { t } from "@/lib/lang";
import { api, apiErrorMessage, type Wine } from "@/lib/api";
import { PURCHASE_LOCATIONS, WINE_TYPES, WINE_VINTAGE_RANGE } from "@backend/shared/recipes";
import type { WineScan } from "@backend/types/recipes";
import { WinePhotoField } from "./wine-photo-field";
import { fillField, NOTHING_SCANNED, scannedFields } from "./wine-scan-fill";

const DEFAULT_TYPE = "red";

export function WineForm({ wine }: { wine?: Wine }) {
  const router = useRouter();

  const [brand, setBrand] = useState(wine?.brand ?? "");
  const [type, setType] = useState<string>(wine?.type ?? DEFAULT_TYPE);
  const [variety, setVariety] = useState(wine?.variety ?? "");
  const [vintage, setVintage] = useState<string>(wine?.vintage ? String(wine.vintage) : "");
  const [countryRegion, setCountryRegion] = useState(wine?.countryRegion ?? "");
  const [purchaseLocation, setPurchaseLocation] = useState<string>(wine?.purchaseLocation ?? "");
  const [rating, setRating] = useState<string>(wine?.rating != null ? String(wine.rating) : "");
  const [notes, setNotes] = useState(wine?.notes ?? "");
  const [imageUrl, setImageUrl] = useState<string | null>(wine?.imageUrl ?? null);

  const [isUploading, setIsUploading] = useState(false);
  const scanned = useRef({ ...NOTHING_SCANNED, type: wine ? "" : DEFAULT_TYPE });

  const [isSaving, setIsSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const applyScan = (scan: WineScan) => {
    const previous = scanned.current;
    const next = scannedFields(scan);
    setBrand((current) => fillField(current, previous.brand, next.brand));
    setType((current) => fillField(current, previous.type, next.type || current));
    setVariety((current) => fillField(current, previous.variety, next.variety));
    setVintage((current) => fillField(current, previous.vintage, next.vintage));
    setCountryRegion((current) => fillField(current, previous.countryRegion, next.countryRegion));
    scanned.current = { ...next, type: previous.type && (next.type || previous.type) };
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();

    if (!brand.trim()) {
      setError(t("Brand is required."));
      return;
    }
    if (!variety.trim()) {
      setError(t("Variety is required."));
      return;
    }

    try {
      setIsSaving(true);
      setError(null);

      const payload = {
        brand: brand.trim(),
        type,
        variety: variety.trim(),
        vintage: vintage ? parseInt(vintage, 10) : null,
        countryRegion: countryRegion.trim() || null,
        purchaseLocation: purchaseLocation || null,
        rating: rating !== "" ? parseInt(rating, 10) : null,
        notes: notes.trim() || null,
        imageUrl,
      };

      if (wine) {
        await api.wines.update(wine.wineId, payload);
      } else {
        await api.wines.create(payload);
      }

      router.push("/recipes/wines");
      router.refresh();
    } catch (err: unknown) {
      console.error("Failed to save wine:", err);
      setError(apiErrorMessage(err, "Save failed"));
      setIsSaving(false);
    }
  };

  return (
    <form onSubmit={handleSubmit} className="space-y-6 max-w-xl mx-auto bg-card p-5 sm:p-7 rounded-2xl ring-1 ring-foreground/10">
      {error && (
        <div className="p-3 text-sm rounded-xl bg-destructive/10 text-destructive border border-destructive/20 font-medium">
          {error}
        </div>
      )}

      <WinePhotoField
        imageUrl={imageUrl}
        scanOnUpload={!wine}
        onImageUrl={setImageUrl}
        onUploading={setIsUploading}
        onScan={applyScan}
      />

      <div className="space-y-2">
        <Label htmlFor="brand" className="text-foreground font-medium">
          {t("Brand / Winery")} <span className="text-destructive">*</span>
        </Label>
        <Input
          id="brand"
          placeholder="e.g. Château Margaux, Salentein, Barefoot..."
          value={brand}
          onChange={(e) => setBrand(e.target.value)}
          required
          className="bg-background"
        />
      </div>

      <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
        <div className="space-y-2">
          <Label htmlFor="type" className="text-foreground font-medium">
            {t("Wine type")} <span className="text-destructive">*</span>
          </Label>
          <select
            id="type"
            value={type}
            onChange={(e) => {
              setType(e.target.value);
              scanned.current.type = "";
            }}
            required
            className="w-full h-10 px-3 text-sm leading-none rounded-md border border-input bg-background text-foreground focus:outline-none focus:ring-2 focus:ring-ring"
          >
            {WINE_TYPES.map((wt) => (
              <option key={wt} value={wt}>
                {t(wt)}
              </option>
            ))}
          </select>
        </div>

        <div className="space-y-2">
          <Label htmlFor="variety" className="text-foreground font-medium">
            {t("Variety / Grape")} <span className="text-destructive">*</span>
          </Label>
          <Input
            id="variety"
            placeholder="e.g. Cabernet Sauvignon, Pinot Noir..."
            value={variety}
            onChange={(e) => setVariety(e.target.value)}
            required
            className="bg-background"
          />
        </div>
      </div>

      <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
        <div className="space-y-2">
          <Label htmlFor="vintage" className="text-foreground font-medium">
            {t("Vintage / Year")} <span className="text-muted-foreground font-normal">({t("optional")})</span>
          </Label>
          <Input
            id="vintage"
            type="number"
            placeholder="e.g. 2019"
            value={vintage}
            onChange={(e) => setVintage(e.target.value)}
            min={WINE_VINTAGE_RANGE.min}
            max={WINE_VINTAGE_RANGE.max}
            className="bg-background"
          />
        </div>

        <div className="space-y-2">
          <Label htmlFor="countryRegion" className="text-foreground font-medium">
            {t("Country / Region")} <span className="text-muted-foreground font-normal">({t("optional")})</span>
          </Label>
          <Input
            id="countryRegion"
            placeholder="e.g. Frankrijk, Bordeaux"
            value={countryRegion}
            onChange={(e) => setCountryRegion(e.target.value)}
            className="bg-background"
          />
        </div>
      </div>

      <div className="space-y-2">
        <Label htmlFor="purchaseLocation" className="text-foreground font-medium">
          {t("Where bought")} <span className="text-muted-foreground font-normal">({t("optional")})</span>
        </Label>
        <select
          id="purchaseLocation"
          value={purchaseLocation}
          onChange={(e) => setPurchaseLocation(e.target.value)}
          className="w-full h-10 px-3 text-sm leading-none rounded-md border border-input bg-background text-foreground focus:outline-none focus:ring-2 focus:ring-ring"
        >
          <option value="">-- {t("Select location")} --</option>
          {PURCHASE_LOCATIONS.map((loc) => (
            <option key={loc} value={loc}>
              {t(loc)}
            </option>
          ))}
        </select>
      </div>

      <div className="space-y-2">
        <div className="flex items-center justify-between">
          <Label htmlFor="rating" className="text-foreground font-medium">
            {t("Rating")} (0-10) <span className="text-muted-foreground font-normal">({t("optional")})</span>
          </Label>
          <span className="text-sm font-bold text-brand">
            {rating !== "" ? `${rating}/10` : "-"}
          </span>
        </div>
        <div className="flex items-center gap-3">
          <input
            id="rating"
            type="range"
            min="0"
            max="10"
            step="1"
            value={rating !== "" ? rating : "5"}
            onChange={(e) => setRating(e.target.value)}
            className="flex-1 accent-brand cursor-pointer"
          />
          {rating !== "" && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              onClick={() => setRating("")}
              className="text-xs text-muted-foreground hover:text-foreground"
            >
              {t("Clear")}
            </Button>
          )}
        </div>
      </div>

      <div className="space-y-2">
        <Label htmlFor="notes" className="text-foreground font-medium">
          {t("Notes / Why you liked it")} <span className="text-muted-foreground font-normal">({t("optional")})</span>
        </Label>
        <Textarea
          id="notes"
          placeholder="e.g. Fruity notes of blackberry, smooth tannins, pairs wonderfully with grilled steak..."
          rows={3}
          value={notes}
          onChange={(e) => setNotes(e.target.value)}
          className="bg-background resize-y"
        />
      </div>

      <div className="flex items-center justify-end gap-3 pt-3 border-t border-border">
        <Button
          type="button"
          variant="outline"
          onClick={() => router.push("/recipes/wines")}
          disabled={isSaving}
          className="text-sm"
        >
          {t("Cancel")}
        </Button>
        <Button
          type="submit"
          disabled={isSaving || isUploading}
          className="bg-brand text-zinc-900 hover:bg-brand-hover text-sm font-medium px-5"
        >
          {isSaving ? t("Saving wine...") : wine ? t("Save Changes") : t("Save Wine")}
        </Button>
      </div>
    </form>
  );
}
