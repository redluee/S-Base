"use client";

import { useEffect, useState } from "react";
import type { PhotoYear } from "@backend/types/photos";
import { apiErrorMessage } from "@/lib/api/core";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { CoverCard } from "../shared/cover";
import { onPhotosChanged } from "../shared/photos-bus";
import { EmptyState, LoadError, Loading } from "../shared/states";
import { countLabel } from "./chapter-event";

export function YearsView({ onPick }: { onPick: (year: string) => void }) {
  const [years, setYears] = useState<PhotoYear[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const load = () =>
      photosApi.years().then(
        (value) => {
          setYears(value);
          setError(null);
        },
        (reason) => setError(apiErrorMessage(reason, "photos.loadFailed")),
      );
    void load();
    return onPhotosChanged(() => void load());
  }, [attempt]);

  if (error) return <LoadError message={error} onRetry={() => setAttempt(attempt + 1)} />;
  if (!years) return <Loading />;
  if (years.length === 0) return <EmptyState title={t("photos.emptyTitle")}>{t("photos.emptyText")}</EmptyState>;

  return (
    <div className="grid grid-cols-[repeat(auto-fit,minmax(min(300px,100%),1fr))] gap-2">
      {years.map((year) => (
        <CoverCard
          key={year.year}
          asset={year.cover}
          large
          label={t("photos.openYear", { year: year.year })}
          onClick={() => onPick(year.year)}
          className="h-[clamp(220px,28vw,360px)] rounded-xl"
        >
          <span className="absolute bottom-4 left-5 flex flex-col gap-1">
            <span className="text-4xl leading-none font-semibold">{year.year}</span>
            <span className="text-sm text-zinc-200">{countLabel(year.count)}</span>
          </span>
        </CoverCard>
      ))}
    </div>
  );
}
