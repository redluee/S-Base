"use client";

import { today } from "@backend/shared/dates";
import type { Sport } from "@backend/types/workout";
import { useEffect, useRef, useState } from "react";
import { BottomSheet } from "@/components/motion/bottom-sheet";
import { useConfirm } from "@/components/ui/confirm-dialog";
import { InlineAlert } from "@/components/ui/inline-alert";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { DayMark } from "./day-mark";
import { formatDay, lastDays } from "./days";
import { SportForm } from "./sport-form";
import { CHOICE, IDLE, PICKED, SportToggles } from "./sport-toggles";
import type { SportActions } from "./use-sports";

/** Logs sports for any of the last seven days and manages the user's own list of sports. */
export function SportSheet({ open, onClose, sports, logs, actions, manage = false }: {
  open: boolean;
  onClose: () => void;
  sports: Sport[];
  logs: { date: string; sportId: number }[];
  actions: SportActions;
  manage?: boolean;
}) {
  const now = today();
  const [picked, setPicked] = useState<string | null>(null);
  const [editing, setEditing] = useState(false);
  const [form, setForm] = useState<Sport | "new" | null>(null);
  const { confirm, dialog } = useConfirm();
  const sheet = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    const panel = sheet.current;
    if (open && panel && !panel.contains(document.activeElement)) panel.focus({ preventScroll: true });
  }, [open, form]);
  const days = lastDays(now, 7);
  const date = picked && days.includes(picked) ? picked : now;
  const own = sports.filter((sport) => !sport.hidden);
  const logged = new Set(logs.filter((entry) => entry.date === date).map((entry) => entry.sportId));
  const managing = manage || editing;
  const title = form === "new" ? t("workout.sports.new") : form ? t("workout.sports.edit", { name: form.name }) : manage ? t("workout.sports.manage") : t("dashboard.sport.add");
  const openForm = (next: Sport | "new" | null) => {
    actions.clearError();
    setForm(next);
  };
  const close = () => {
    setPicked(null);
    setEditing(false);
    openForm(null);
    onClose();
  };
  const remove = async (sport: Sport) => {
    const ok = await confirm(t("workout.sports.removeTitle", { name: sport.name }), { description: t("workout.sports.removeText") });
    if (ok && (await actions.remove(sport.sportId))) openForm(null);
  };
  return (
    <>
      <BottomSheet
        open={open}
        onClose={close}
        label={title}
        header={<h2 className="px-4 pt-1 pb-3 text-base font-medium">{title}</h2>}
        sheetRef={(element) => {
          sheet.current = element;
        }}
        centered
      >
        <div className="flex flex-col gap-4 overflow-y-auto px-4 pb-1">
          {actions.error && <InlineAlert>{actions.error}</InlineAlert>}
          {form ? (
            <SportForm
              key={form === "new" ? "new" : form.sportId}
              sport={form === "new" ? null : form}
              busy={actions.busy}
              onSave={async (input) => {
                if (await actions.save(input, form === "new" ? undefined : form.sportId)) openForm(null);
              }}
              onCancel={() => openForm(null)}
              onRemove={form === "new" ? undefined : () => void remove(form)}
            />
          ) : (
            <>
              {!managing && (
                <div role="group" aria-label={t("dashboard.sport.day")} className="grid grid-cols-7 gap-1">
                  {days.map((day) => (
                    <button
                      key={day}
                      type="button"
                      aria-pressed={day === date}
                      aria-label={formatDay(day, { weekday: "long", day: "numeric", month: "long" })}
                      onClick={() => setPicked(day)}
                      className={cn(CHOICE, "min-h-14 flex-col justify-center gap-0.5 text-xs", day === date ? PICKED : IDLE)}
                    >
                      <span aria-hidden="true">{formatDay(day, { weekday: "short" })}</span>
                      <span aria-hidden="true" className="text-sm font-medium tabular-nums">{Number(day.slice(8))}</span>
                    </button>
                  ))}
                </div>
              )}
              {own.length === 0 && <p className="text-sm text-muted-foreground">{t("workout.sports.empty")}</p>}
              <SportToggles
                sports={own}
                logged={logged}
                busy={actions.busy}
                editing={managing}
                onPick={(sport, on) => (managing ? openForm(sport) : void actions.toggle(date, sport.sportId, on))}
                onAdd={() => openForm("new")}
              />
              {!manage && own.length > 0 && (
                <button
                  type="button"
                  onClick={() => setEditing(!editing)}
                  className="min-h-11 cursor-pointer self-start rounded-lg text-sm text-muted-foreground underline underline-offset-4 outline-none hover:text-foreground focus-visible:ring-2 focus-visible:ring-white"
                >
                  {editing ? t("workout.sports.editDone") : t("workout.sports.manage")}
                </button>
              )}
              {!managing && (
                <ul className="flex flex-wrap gap-x-5 gap-y-1 text-xs text-muted-foreground">
                  {(["workout", "sport", "both", "rest"] as const).map((kind) => (
                    <li key={kind} className="flex items-center gap-1.5">
                      <DayMark kind={kind} />
                      {kind === "both" ? `${t("dashboard.sport.workout")} + ${t("dashboard.sport.which")}` : t(kind === "sport" ? "dashboard.sport.which" : `dashboard.sport.${kind}`)}
                    </li>
                  ))}
                </ul>
              )}
            </>
          )}
        </div>
      </BottomSheet>
      {dialog}
    </>
  );
}
