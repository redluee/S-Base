/* eslint-disable @next/next/no-img-element -- TMDB logos are hotlinked as-is; next/image would proxy them through our server. */
import { useState } from "react";
import { tmdbImageUrl } from "@backend/shared/movies";
import type { MovieProvider, MovieStreaming } from "@backend/types/movies";
import { t } from "@/lib/lang";

/** Subscription services that stream the movie in the Netherlands (TMDB, data by JustWatch). */
export function DetailStreaming({ streaming }: { streaming: MovieStreaming }) {
  return (
    <section className="animate-mov-rise flex flex-col gap-2.5 [animation-delay:80ms]">
      <h2 className="mov-eyebrow-sm text-mov-muted">{t("movies.detail.streaming")}</h2>
      {streaming.providers.length > 0 ? (
        <ul className="flex flex-wrap gap-2">
          {streaming.providers.map((provider) => (
            <li key={provider.id}>
              <ProviderChip provider={provider} link={streaming.link} />
            </li>
          ))}
        </ul>
      ) : (
        <p className="text-mov-meta text-mov-muted">{t("movies.detail.streamingNone")}</p>
      )}
      <p className="text-xs text-mov-subtle">{t("movies.detail.streamingSource")}</p>
    </section>
  );
}

function ProviderChip({ provider, link }: { provider: MovieProvider; link: string | null }) {
  const [failed, setFailed] = useState(false);
  const logo = tmdbImageUrl(provider.logoPath, "w92");
  const content = (
    <>
      {logo && !failed ? (
        <img
          src={logo}
          alt=""
          aria-hidden="true"
          loading="lazy"
          decoding="async"
          referrerPolicy="no-referrer"
          onError={() => setFailed(true)}
          className="size-8 shrink-0 rounded-lg object-cover"
        />
      ) : (
        <span aria-hidden="true" className="size-8 shrink-0 rounded-lg bg-mov-raised" />
      )}
      <span className="text-mov-meta font-medium text-mov-soft">{provider.name}</span>
    </>
  );
  const chip = "flex h-11 items-center gap-2.5 rounded-full bg-mov-surface py-1.5 pr-4 pl-1.5";
  if (!link) return <span className={chip}>{content}</span>;
  return (
    <a
      href={link}
      target="_blank"
      rel="noopener noreferrer"
      aria-label={t("movies.detail.streamingOpen", { name: provider.name })}
      className={`${chip} mov-press mov-focus`}
    >
      {content}
    </a>
  );
}
