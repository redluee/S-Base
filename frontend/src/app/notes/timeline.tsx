"use client";

import { useEffect, useMemo, useRef } from "react";
import { t } from "@/lib/lang";
import { TimelineRowView } from "./entry-row";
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
import { Chip, ContextDot, type ToastState } from "./ui";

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
  const projects = useMemo(() => pinnedProjects(store.items.values()), [store.items]);
  const chips = useMemo(() => filterChips(projects), [projects]);
  const days = useMemo(() => groupByDay(timelineRows(store.items.values(), filter)), [store.items, filter]);
  const end = useRef<HTMLDivElement>(null);
  const touch = useRef<{ x: number; y: number } | null>(null);
  const count = days.reduce((n, d) => n + d.rows.length, 0);

  useEffect(() => {
    end.current?.scrollIntoView({ block: "end" });
  }, [count, filter]);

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
        className="sticky top-0 z-20 -mx-4 flex gap-2 overflow-x-auto bg-background px-4 py-2"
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
      {days.map((day) => (
        <div key={day.day} className="flex flex-col gap-2">
          <h2 className="sticky top-[60px] z-10 self-center rounded-full bg-background/90 px-3 py-1 text-xs text-muted-foreground first-letter:uppercase">
            {dayLabel(day.day)}
          </h2>
          {day.rows.map((row) => (
            <TimelineRowView key={row.item.id} item={row.item} onToast={onToast} onConflict={onConflict} />
          ))}
        </div>
      ))}
      <div ref={end} />
    </section>
  );
}
