"use client";

import { PHOTO_COLORS } from "@backend/shared/photos";
import type { PhotoSearchResult } from "@backend/types/photos";
import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { ActionErrorScope } from "@/components/ui/action-error";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { useActionError } from "@/lib/use-action-error";
import { onPhotosChanged } from "../shared/photos-bus";
import { AssetBrowser } from "./asset-browser";
import { searchHref, SEARCH_EXAMPLES, withColor } from "./search-examples";
import { useLocalAssets } from "./use-local-assets";
import { PageTitle } from "../shared/states";

export function SearchClient({ query }: { query: string }) {
  const [result, setResult] = useState<PhotoSearchResult | null>(null);
  const { assets, setAssets, update, remove } = useLocalAssets();
  const actionError = useActionError();
  const { error, report } = actionError;

  const load = useCallback(async () => {
    if (!query) return;
    try {
      const next = await photosApi.search(query);
      setResult(next);
      setAssets(next.assets);
    } catch (err) {
      report(err, "photos.search.failed");
    }
  }, [query, report, setAssets]);

  useEffect(() => {
    void Promise.resolve().then(load);
    return onPhotosChanged(() => void load());
  }, [load]);

  return (
    <ActionErrorScope state={actionError} className="flex flex-col gap-4 py-4">
      <PageTitle>{t("photos.search.title")}</PageTitle>
      {result && result.chips.length > 0 && (
        <ul aria-label={t("photos.search.understood")} className="flex flex-wrap gap-2">
          {result.chips.map((chip) => (
            <li key={`${chip.kind}-${chip.label}`} className="flex min-h-9 items-center gap-1.5 rounded-full bg-secondary px-3.5 text-sm">
              <span className="text-muted-foreground">{t(`photos.search.chip.${chip.kind}`)}</span>
              {chip.label}
            </li>
          ))}
        </ul>
      )}
      {!query && (
        <ul aria-label={t("photos.search.examples")} className="flex flex-wrap gap-2">
          {SEARCH_EXAMPLES.map((example) => (
            <li key={example}>
              <Link href={searchHref(example)} className="flex min-h-11 items-center rounded-full border border-border px-4 text-sm hover:bg-white/10">
                {example}
              </Link>
            </li>
          ))}
        </ul>
      )}
      <ul aria-label={t("photos.search.colors")} className="flex flex-wrap gap-1">
        {PHOTO_COLORS.map((color) => (
          <li key={color.key}>
            <Link href={searchHref(withColor(query, color.key))} aria-label={color.key} title={color.key} className="flex size-11 items-center justify-center rounded-full focus-visible:ring-3 focus-visible:ring-ring">
              <span className="size-7 rounded-full ring-2 ring-white/25 ring-offset-2 ring-offset-background" style={{ backgroundColor: color.hex }} />
            </Link>
          </li>
        ))}
      </ul>
      {query && !result && !error && <p role="status" className="text-sm text-muted-foreground">{t("photos.search.busy")}</p>}
      {result && !result.semantic && <p className="max-w-prose text-sm text-pretty text-muted-foreground">{t("photos.search.noSemantic")}</p>}
      {result && (
        <p role="status" className="text-sm text-muted-foreground">
          {assets.length === 0 ? t("photos.search.none", { query }) : t(assets.length === 1 ? "photos.search.one" : "photos.search.many", { count: String(assets.length), query })}
        </p>
      )}
      <AssetBrowser pages={{ assets, update, remove, reload: load }} />
    </ActionErrorScope>
  );
}
