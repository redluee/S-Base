import { Check } from "lucide-react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import type { ChecklistPreview, CollectionPreview, TilePreview, WishlistPreview } from "../engine/previews";
import { Photo } from "../shared/fields/photo";
import { displayTitle } from "../shared/parsers";
import { formatRange } from "../shared/price";

const muted = "text-xs text-muted-foreground";

function Wishes({ preview, color }: { preview: WishlistPreview; color: string }) {
  if (preview.open === 0) return <p className={muted}>{t("lists.tile.wishes.empty")}</p>;
  const priced = preview.total.min > 0 || preview.total.max > 0;
  return (
    <div className="flex flex-col gap-2">
      {preview.images.length > 0 && (
        <div className="flex gap-1.5" aria-hidden="true">
          {preview.images.map((url) => (
            <Photo key={url} url={url} className="size-12 flex-1 rounded-lg" />
          ))}
        </div>
      )}
      {priced && (
        <p className="text-lg leading-tight font-medium text-foreground tabular-nums" style={{ color }}>
          {formatRange(preview.total)}
        </p>
      )}
      <p className={muted}>
        {t("lists.tile.wishes.open", { count: String(preview.open) })}
        {preview.total.unpriced > 0 && ` · ${t("lists.tile.wishes.unpriced", { count: String(preview.total.unpriced) })}`}
      </p>
    </div>
  );
}

function Ring({ done, total, color }: { done: number; total: number; color: string }) {
  const radius = 18;
  const circumference = 2 * Math.PI * radius;
  const share = total === 0 ? 0 : done / total;
  return (
    <span className="relative flex size-12 shrink-0 items-center justify-center" role="img" aria-label={t("lists.tile.progress", { done: String(done), total: String(total) })}>
      <svg viewBox="0 0 44 44" className="absolute inset-0 size-full -rotate-90" aria-hidden="true">
        <circle cx="22" cy="22" r={radius} fill="none" strokeWidth="4" className="stroke-foreground/10" />
        <circle
          cx="22"
          cy="22"
          r={radius}
          fill="none"
          strokeWidth="4"
          strokeLinecap="round"
          stroke={color}
          strokeDasharray={circumference}
          strokeDashoffset={circumference * (1 - share)}
          className="transition-[stroke-dashoffset] duration-500 ease-out motion-reduce:transition-none"
        />
      </svg>
      {total > 0 && done === total ? (
        <Check className="size-5" style={{ color }} strokeWidth={3} aria-hidden="true" />
      ) : (
        <span className="text-[11px] font-medium text-foreground tabular-nums">
          {done}/{total}
        </span>
      )}
    </span>
  );
}

function Checks({ preview, color }: { preview: ChecklistPreview; color: string }) {
  const { done, total } = preview.progress;
  if (total === 0) return <p className={muted}>{t("lists.tile.check.empty")}</p>;
  return (
    <div className="flex items-center gap-3">
      <Ring done={done} total={total} color={color} />
      <p className={cn("min-w-0 flex-1 text-sm leading-snug", preview.next ? "line-clamp-2 text-foreground" : muted)}>
        {preview.next ? (
          <>
            <span className={cn(muted, "block")}>{t("lists.tile.check.next")}</span>
            {preview.next.title}
          </>
        ) : (
          t("lists.tile.check.done")
        )}
      </p>
    </div>
  );
}

function Collection({ preview, color }: { preview: CollectionPreview; color: string }) {
  if (preview.style === "quotes") {
    if (!preview.quote) return <p className={muted}>{t("lists.tile.quotes.empty")}</p>;
    return (
      <figure className="flex flex-col gap-1.5">
        <span aria-hidden="true" className="font-display text-3xl leading-none" style={{ color }}>
          “
        </span>
        <blockquote className="line-clamp-4 text-sm leading-snug text-pretty text-foreground">{preview.quote.title}</blockquote>
        {preview.quote.author && <figcaption className={muted}>{preview.quote.author}</figcaption>}
      </figure>
    );
  }
  if (preview.count === 0 && preview.busy.length === 0) return <p className={muted}>{t("lists.tile.collection.empty")}</p>;
  const lines = preview.style === "stages" && preview.busy.length > 0 ? preview.busy : preview.first;
  return (
    <div className="flex flex-col gap-1.5">
      <p className="text-lg leading-tight font-medium tabular-nums" style={{ color }}>
        {preview.style === "stages" && preview.busy.length > 0
          ? t("lists.tile.stages.busy", { count: String(preview.busy.length) })
          : t("lists.tile.collection.count", { count: String(preview.count) })}
      </p>
      <ul className="flex flex-col gap-0.5">
        {lines.map((item) => (
          <li key={item.id} className="truncate text-xs text-muted-foreground">
            {displayTitle(item)}
          </li>
        ))}
      </ul>
    </div>
  );
}

export function TilePreviewView({ preview, color }: { preview: TilePreview; color: string }) {
  if (preview.kind === "wishlist") return <Wishes preview={preview} color={color} />;
  if (preview.kind === "checklist") return <Checks preview={preview} color={color} />;
  return <Collection preview={preview} color={color} />;
}
