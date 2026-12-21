"use client";

import { useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from "react";
import { t } from "@/lib/lang";
import { rowHome, rowTopics, TimelineRowCard } from "./entry-row";
import { useStore } from "./store-context";
import {
  dayKey,
  filterChips,
  filterKey,
  groupByDay,
  neighbourFilter,
  pinnedProjects,
  type TimelineFilter,
  timelineRows,
} from "./timeline-helpers";
import { hasOlder, initialOldest, olderOldest, visibleDays } from "./timeline-window";
import { Chip, ContextDot, type ToastState } from "./ui";
import { useHeaderOffset } from "./use-header-offset";

function dayLabel(day: string): string {
  const now = Date.now();
  if (day === dayKey(now)) return t("notes.timeline.today");
  if (day === dayKey(now - 86_400_000)) return t("notes.timeline.yesterday");
  return new Date(`${day}T12:00:00`).toLocaleDateString("nl-NL", { weekday: "long", day: "numeric", month: "long" });
}

interface TimelineProps {
  filter: TimelineFilter;
  onFilter: (filter: TimelineFilter) => void;
  onToast: (toast: ToastState) => void;
  onConflict: (id: string) => void;
}

export function Timeline({ filter, onFilter, onToast, onConflict }: TimelineProps) {
  const store = useStore();
  const headerOffset = useHeaderOffset();
  const projects = useMemo(() => pinnedProjects(store.items.values()), [store.items]);
  const chips = useMemo(() => filterChips(projects), [projects]);
  const days = useMemo(() => groupByDay(timelineRows(store.items.values(), filter)), [store.items, filter]);
  const key = filterKey(filter);
  const [windowed, setWindowed] = useState<{ key: string; oldest: string } | null>(null);
  const oldest = windowed?.key === key ? windowed.oldest : initialOldest(days);
  const shown = useMemo(() => visibleDays(days, oldest), [days, oldest]);
  const older = hasOlder(days, oldest);
  const end = useRef<HTMLDivElement>(null);
  const top = useRef<HTMLDivElement>(null);
  const anchor = useRef<number | null>(null);
  const touch = useRef<{ x: number; y: number } | null>(null);
  const lastId = days.at(-1)?.rows.at(-1)?.item.id ?? "";

  const loadOlder = useCallback(() => {
    if (oldest === null || !hasOlder(days, oldest)) return;
    anchor.current = document.documentElement.scrollHeight - window.scrollY;
    setWindowed({ key, oldest: olderOldest(days, oldest) });
  }, [days, oldest, key]);

  useLayoutEffect(() => {
    end.current?.scrollIntoView({ block: "end", behavior: "instant" });
  }, [key, lastId]);

  useLayoutEffect(() => {
    if (anchor.current === null) return;
    window.scrollTo({ top: document.documentElement.scrollHeight - anchor.current, behavior: "instant" });
    anchor.current = null;
  }, [oldest]);

  useEffect(() => {
    const target = top.current;
    if (!older || !target || typeof IntersectionObserver === "undefined") return;
    const observer = new IntersectionObserver((entries) => {
      if (entries.some((entry) => entry.isIntersecting)) loadOlder();
    }, { rootMargin: "600px 0px 0px 0px" });
    observer.observe(target);
    return () => observer.disconnect();
  }, [older, loadOlder]);

  const chipLabel = (chip: TimelineFilter) => {
    if (chip.kind === "all") return t("notes.filter.all");
    if (chip.kind === "noHome") return t("notes.filter.noHome");
    if (chip.kind === "context") return t(`notes.context.${chip.context}`);
    const project = projects.find((p) => p.id === chip.projectId);
    return project?.data.name ?? "";
  };

  return (
    <section
      className="flex flex-col gap-3"
      onTouchStart={(e) => {
        const p = e.touches[0];
        if (p) touch.current = { x: p.clientX, y: p.clientY };
      }}
      onTouchEnd={(e) => {
        const start = touch.current;
        const p = e.changedTouches[0];
        touch.current = null;
        if (!start || !p) return;
        const dx = p.clientX - start.x;
        if (Math.abs(dx) > 70 && Math.abs(dx) > 2 * Math.abs(p.clientY - start.y))
          onFilter(neighbourFilter(chips, filter, dx < 0 ? 1 : -1));
      }}
    >
      <div
        role="group"
        aria-label={t("notes.filter.label")}
        style={{ top: headerOffset }}
        className="sticky z-20 -mx-4 flex gap-2 overflow-x-auto bg-background px-4 py-2"
      >
        {chips.map((chip) => (
          <Chip key={filterKey(chip)} active={filterKey(chip) === filterKey(filter)} onClick={() => onFilter(chip)}>
            {chip.kind === "context" ? <ContextDot context={chip.context} /> : null}
            {chip.kind === "project" ? (
              <ContextDot context={projects.find((p) => p.id === chip.projectId)?.context ?? null} />
            ) : null}
            {chipLabel(chip)}
          </Chip>
        ))}
      </div>
      {!store.ready ? <p className="text-sm text-muted-foreground">{t("notes.loading")}</p> : null}
      {store.ready && days.length === 0 ? (
        <p className="py-12 text-center text-sm text-muted-foreground">{t("notes.timeline.empty")}</p>
      ) : null}
      {older ? (
        <div ref={top} className="flex justify-center">
          <button
            type="button"
            onClick={loadOlder}
            className="min-h-11 rounded-lg px-4 text-sm text-muted-foreground hover:bg-foreground/[0.06] motion-safe:transition-colors focus-visible:outline-2 focus-visible:outline-brand"
          >
            {t("notes.timeline.older")}
          </button>
        </div>
      ) : null}
      {shown.map((day) => (
        <div key={day.day} className="flex flex-col gap-2">
          <h2
            style={{ top: headerOffset + 60 }}
            className="sticky z-10 self-center rounded-full bg-background/90 px-3 py-1 text-xs text-muted-foreground first-letter:uppercase">
            {dayLabel(day.day)}
          </h2>
          {day.rows.map((row) => (
            <TimelineRowCard
              key={row.item.id}
              item={row.item}
              home={rowHome(row.item, store.get)}
              topics={rowTopics(row.item, store.get)}
              onToast={onToast}
              onConflict={onConflict}
            />
          ))}
        </div>
      ))}
      <div ref={end} />
    </section>
  );
}
