"use client";

import { useCallback, useState } from "react";
import type { MovieRecommendations, Recommendation } from "@backend/types/movies";
import { apiErrorMessage } from "@/lib/api/core";
import { moviesApi } from "@/lib/api/movies";
import { t } from "@/lib/lang";
import { genreLabel } from "./library-genres";
import { LoadMore } from "./load-more";
import { Onboarding } from "./onboarding";
import type { MoviesScreenProps } from "./screen-types";
import { Segmented } from "./segmented";
import { Action, EmptyNote, Notice, ScreenHeader, cx, panel } from "./ui";
import { recall, remember } from "./screen-memory";
import { useInfiniteList } from "./use-infinite-list";
import { useRecommendations } from "./voor-jou-data";
import { VoorJouHero } from "./voor-jou-hero";
import { VoorJouList } from "./voor-jou-list";

const noItems: Recommendation[] = [];
const recommendationKey = (item: Recommendation) => item.movie.tconst;

const todayLabel = new Intl.DateTimeFormat("nl-NL", {
  weekday: "short",
  day: "numeric",
  month: "short",
  timeZone: "Europe/Amsterdam",
});

/** "Voor jou": hero top match, genre filter, "Meer voor jou" list (desktop grid), cold-start onboarding card. */
export function VoorJou({ revision, onChanged, openLog, openSearch }: MoviesScreenProps) {
  const [genre, setGenreState] = useState(() => recall<string>("voorJou.genre") ?? "");
  const setGenre = useCallback((value: string) => {
    remember("voorJou.genre", value);
    setGenreState(value);
  }, []);
  const { data, dataGenre, loading, error, retry, markOwnChange } = useRecommendations(genre, revision);
  const listId = data?.listId;
  const loadPage = useCallback(
    (offset: number) => moviesApi.recommendations({ ...(dataGenre ? { genre: dataGenre } : {}), offset, listId }),
    [dataGenre, listId],
  );
  const more = useInfiniteList({
    source: data,
    first: data?.items ?? noItems,
    firstHasMore: data?.hasMore ?? false,
    loadPage,
    keyOf: recommendationKey,
    memoryKey: "voorJou.more",
  });
  const [saved, setSaved] = useState<Record<string, boolean>>({});
  const [busy, setBusy] = useState<Record<string, boolean>>({});
  const [saveError, setSaveError] = useState("");
  const [onboarding, setOnboarding] = useState(false);
  const [genres, setGenres] = useState<string[]>(() => recall<MovieRecommendations>("voorJou.recommendations.")?.genres ?? []);
  if (data && !genre && data.genres.join("|") !== genres.join("|")) setGenres(data.genres);

  async function toggleSave(item: Recommendation) {
    const { tconst } = item.movie;
    const next = !saved[tconst];
    setBusy((value) => ({ ...value, [tconst]: true }));
    setSaved((value) => ({ ...value, [tconst]: next }));
    try {
      await moviesApi.updateEntry(tconst, { onWatchlist: next });
      setSaveError("");
      markOwnChange();
      onChanged();
    } catch (err) {
      setSaved((value) => ({ ...value, [tconst]: !next }));
      setSaveError(apiErrorMessage(err, "movies.failed"));
    } finally {
      setBusy((value) => ({ ...value, [tconst]: false }));
    }
  }

  const coldStart = data?.coldStart ?? false;
  const filterOptions = [
    { value: "", label: t("movies.voorJou.all") },
    ...genres.map((name) => ({ value: name, label: genreLabel(name), fullLabel: genreLabel(name) })),
  ];
  const { items } = more;

  return (
    <div className="flex flex-col gap-6 lg:gap-7">
      <ScreenHeader
        eyebrow={t("movies.voorJou.eyebrow", { date: todayLabel.format(new Date()) })}
        title={t(coldStart ? "movies.voorJou.titleCold" : "movies.voorJou.title")}
        onLog={() => openLog()}
        onSearch={openSearch}
      />

      {error && (
        <Notice error>
          {error}{" "}
          <button type="button" onClick={retry} className="mov-focus cursor-pointer font-semibold underline">
            {t("movies.retry")}
          </button>
        </Notice>
      )}
      {saveError && <Notice error>{saveError}</Notice>}

      {!data && !error && <LoadingState />}

      {data && coldStart && <ColdStartCard onStart={() => setOnboarding(true)} />}

      {data?.top && (
        <VoorJouHero
          key={data.top.movie.tconst}
          recommendation={data.top}
          coldStart={coldStart}
          saved={Boolean(saved[data.top.movie.tconst])}
          busy={Boolean(busy[data.top.movie.tconst])}
          onToggleSave={() => data.top && void toggleSave(data.top)}
          onWatched={(movie) => openLog(movie)}
        />
      )}

      {data && !data.top && !coldStart && <EmptyNote>{t("movies.voorJou.empty")}</EmptyNote>}

      {data?.top && (
        <section aria-labelledby="voor-jou-more" className="flex flex-col gap-3 lg:gap-4">
          <div className="flex flex-col gap-4 lg:flex-row-reverse lg:flex-wrap lg:items-center lg:justify-between">
            {genres.length > 0 && (
              <div className="-mx-5 overflow-x-auto px-5 [scrollbar-width:none] lg:mx-0 lg:px-0">
                <Segmented
                  label={t("movies.voorJou.genre")}
                  options={filterOptions}
                  value={genre}
                  onChange={setGenre}
                  className="w-full min-w-[440px] lg:w-[480px]"
                />
              </div>
            )}
            <div className="flex items-baseline justify-between gap-4 lg:mr-auto">
              <h3 id="voor-jou-more" className="font-mov-display text-mov-step text-mov-fg lg:text-[22px]">
                {t("movies.voorJou.more")}
              </h3>
              <span className="mov-eyebrow-sm text-mov-muted tabular-nums lg:hidden">
                {items.length === 1 ? t("movies.voorJou.countOne") : t("movies.voorJou.count", { count: String(items.length) })}
              </span>
            </div>
          </div>
          {items.length === 0 && !loading ? (
            <EmptyNote>{t(genre ? "movies.voorJou.emptyGenre" : "movies.voorJou.empty")}</EmptyNote>
          ) : (
            <VoorJouList
              items={items}
              dimmed={loading}
              saved={(tconst) => Boolean(saved[tconst])}
              busy={(tconst) => Boolean(busy[tconst])}
              onToggleSave={(item) => void toggleSave(item)}
            />
          )}
          {!loading && <LoadMore list={more} />}
        </section>
      )}

      <Onboarding
        open={onboarding}
        onClose={() => setOnboarding(false)}
        onChanged={onChanged}
      />
    </div>
  );
}

function ColdStartCard({ onStart }: { onStart: () => void }) {
  return (
    <section className={cx(panel, "relative isolate flex flex-col gap-3 overflow-hidden animate-mov-rise lg:flex-row lg:items-center lg:gap-6 lg:p-7")}>
      <div aria-hidden="true" className="absolute -top-20 -right-16 -z-10 size-48 rounded-full bg-mov-accent opacity-10" />
      <div className="flex min-w-0 flex-1 flex-col gap-1.5">
        <h2 className="font-mov-display text-mov-amount text-mov-strong">{t("movies.voorJou.cold.title")}</h2>
        <p className="max-w-[520px] text-mov-body text-mov-subtle">{t("movies.voorJou.cold.body")}</p>
      </div>
      <Action onClick={onStart} className="mt-1 self-start lg:mt-0 lg:self-center">
        {t("movies.voorJou.cold.action")}
      </Action>
    </section>
  );
}

function LoadingState() {
  return (
    <div role="status" aria-label={t("movies.loading")} className="flex flex-col gap-4">
      <div className="h-[300px] animate-pulse rounded-mov-card bg-mov-surface lg:h-[340px]" />
      {[0, 1, 2].map((index) => (
        <div key={index} className="h-[108px] animate-pulse rounded-mov-card bg-mov-surface lg:hidden" />
      ))}
    </div>
  );
}
