"use client";

import { Fragment, useMemo, useState } from "react";
import { createPortal } from "react-dom";
import type { FinanceSubscription } from "@backend/types/finance";
import { financeApi } from "@/lib/api/finance";
import { t } from "@/lib/lang";
import { AddSubscriptionSheet } from "./add-subscription";
import { formatCount, formatMoney } from "./lib/finance-format";
import { orderSubscriptions, subscriptionCounts } from "./lib/finance-subscriptions";
import type { SubscriptionsProps } from "./screen-types";
import { Sheet } from "./sheet";
import { ShapeIcon, financeShapes } from "./shapes";
import { SubscriptionRow, type SubscriptionRowActions } from "./subscription-row";
import { mergePress, usePress } from "@/components/motion/use-press";
import { Action, EmptyNote, Notice, ScreenTitle, cx, errorText, fieldLabelClass, inputClass } from "./ui";

function nameList(names: string[]): string {
  if (names.length < 2) return names.join("");
  return `${names.slice(0, -1).join(", ")} ${t("finance.subs.and")} ${names[names.length - 1]}`;
}

export function Subscriptions({
  data,
  subscriptions,
  today,
  refreshSubscriptions,
  invalidateTransactions,
  toast,
}: SubscriptionsProps) {
  const ordered = useMemo(() => orderSubscriptions(subscriptions.entries), [subscriptions.entries]);
  const counts = subscriptionCounts(ordered);
  const firstInactive = ordered.find((entry) => !entry.active)?.id;

  const [expanded, setExpanded] = useState<string | null>(null);
  const [selecting, setSelecting] = useState(false);
  const [selected, setSelected] = useState<string[]>([]);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [adding, setAdding] = useState(false);
  const [merging, setMerging] = useState(false);
  const [mergeName, setMergeName] = useState("");
  const [mergeBusy, setMergeBusy] = useState(false);
  const [mergeError, setMergeError] = useState("");

  const selectedEntries = ordered.filter((entry) => selected.includes(entry.id));

  /** A subscription change can reclassify transactions, so the transaction cache is dropped too. */
  async function reload() {
    invalidateTransactions();
    await refreshSubscriptions();
  }

  async function mutate(entry: FinanceSubscription, action: () => Promise<unknown>, message: string) {
    setBusyId(entry.id);
    try {
      await action();
      await reload();
      toast(message);
    } finally {
      setBusyId(null);
    }
  }

  const actions: SubscriptionRowActions = {
    toggle: async (entry) => {
      try {
        await mutate(
          entry,
          () => financeApi.setSubscriptionInactive(entry.id, !entry.inactive),
          t(entry.inactive ? "finance.subs.nowActive" : "finance.subs.nowInactive", { name: entry.name }),
        );
      } catch (err) {
        toast(errorText(err));
      }
    },
    rename: (entry, name) =>
      mutate(entry, () => financeApi.renameSubscription(entry.id, name), t("finance.subs.renamed", { name })),
    remove: async (entry) => {
      await mutate(entry, () => financeApi.excludeSubscription(entry.id), t("finance.subs.deleted", { name: entry.name }));
      setExpanded(null);
    },
  };

  function toggleSelecting() {
    setSelecting((value) => !value);
    setSelected([]);
    setExpanded(null);
  }

  function tap(entry: FinanceSubscription) {
    if (selecting)
      setSelected((value) => (value.includes(entry.id) ? value.filter((id) => id !== entry.id) : [...value, entry.id]));
    else setExpanded((value) => (value === entry.id ? null : entry.id));
  }

  function openMerge() {
    if (selectedEntries.length < 2) return;
    setMergeName(selectedEntries[0].name);
    setMergeError("");
    setMerging(true);
  }

  async function merge() {
    if (selectedEntries.length < 2 || mergeBusy) return;
    const name = mergeName.trim() || selectedEntries[0].name;
    setMergeBusy(true);
    setMergeError("");
    try {
      await financeApi.mergeManySubscriptions(
        selectedEntries.map((entry) => entry.id),
        name,
      );
      await reload();
      setMerging(false);
      setSelecting(false);
      setSelected([]);
      toast(t("finance.subs.merged", { name }));
    } catch (err) {
      setMergeError(errorText(err));
      await reload().catch(() => undefined);
    } finally {
      setMergeBusy(false);
    }
  }

  return (
    <section aria-label={t("finance.subscriptions")} className="mx-auto flex w-full max-w-[720px] flex-col gap-5">
      <ScreenTitle>{t("finance.subscriptions")}</ScreenTitle>

      <div className="relative flex flex-col gap-1.5 overflow-hidden rounded-fin-sheet bg-fin-budget px-[22px] pt-[22px] pb-6">
        <svg aria-hidden="true" viewBox="0 0 24 24" className="absolute -top-[50px] -right-[60px] size-[220px] text-fin-accent/14">
          <path d={financeShapes.ring} fill="currentColor" fillRule="evenodd" />
        </svg>
        <span className="fin-eyebrow relative text-fin-budget-label">{t("finance.subs.monthlyTotal")}</span>
        <span className="fin-num relative text-fin-total text-fin-strong">{formatMoney(subscriptions.monthlyCents)}</span>
        <span className="relative text-sm font-medium text-fin-budget-note">
          {t("finance.subs.summary", {
            active: formatCount(counts.active),
            yearly: formatMoney(subscriptions.yearlyCents),
          })}
        </span>
      </div>

      <div className="flex flex-wrap gap-2">
        <Action aria-haspopup="dialog" className="pr-5 pl-4" onClick={() => setAdding(true)}>
          <svg viewBox="0 0 24 24" className="size-4" fill="none" stroke="currentColor" strokeWidth="3" strokeLinecap="round" aria-hidden="true">
            <line x1="12" y1="4" x2="12" y2="20" />
            <line x1="4" y1="12" x2="20" y2="12" />
          </svg>
          {t("finance.subscriptions.add")}
        </Action>
        {ordered.length > 1 && (
          <Action variant="secondary" aria-pressed={selecting} onClick={toggleSelecting}>
            {t(selecting ? "finance.subs.cancelSelect" : "finance.subs.select")}
          </Action>
        )}
      </div>

      {selecting && <p className="-mt-1.5 text-sm text-fin-muted">{t("finance.subs.selectHint")}</p>}

      {ordered.length === 0 ? (
        <EmptyNote>{t("finance.subscriptions.empty")}</EmptyNote>
      ) : (
        <ul className={cx("flex flex-col gap-2.5", selecting && "pb-20")}>
          {ordered.map((entry, index) => (
            <Fragment key={entry.id}>
              {entry.id === firstInactive && (
                <li aria-hidden="true" className="fin-eyebrow-sm px-1.5 pt-3 text-fin-muted">
                  {t("finance.subs.inactiveDivider")}
                </li>
              )}
              <SubscriptionRow
                entry={entry}
                accounts={data.accounts}
                today={today}
                index={index}
                selecting={selecting}
                selected={selected.includes(entry.id)}
                expanded={expanded === entry.id}
                busy={busyId === entry.id}
                onTap={() => tap(entry)}
                actions={actions}
              />
            </Fragment>
          ))}
        </ul>
      )}

      {selecting && <MergeButton count={selectedEntries.length} open={merging} onClick={openMerge} />}

      <AddSubscriptionSheet
        open={adding}
        data={data}
        onClose={() => setAdding(false)}
        onAdded={async (name) => {
          await reload();
          toast(t("finance.subs.added", { name }));
        }}
      />

      <Sheet
        open={merging}
        onClose={() => {
          if (!mergeBusy) setMerging(false);
        }}
        title={t("finance.subs.mergeTitle")}
        caption={t("finance.subs.selected", { count: formatCount(selectedEntries.length) })}
        icon={<ShapeIcon shape="ring" className="size-7 text-fin-accent" />}
      >
        <form
          className="flex flex-col gap-3.5"
          aria-busy={mergeBusy}
          onSubmit={(event) => {
            event.preventDefault();
            void merge();
          }}
        >
          <p className="text-fin-body text-fin-soft">
            {t("finance.subs.mergeIntro", { names: nameList(selectedEntries.map((entry) => entry.name)) })}
          </p>
          <label className={fieldLabelClass}>
            {t("finance.subs.newName")}
            <input
              type="text"
              className={inputClass}
              value={mergeName}
              maxLength={120}
              disabled={mergeBusy}
              onChange={(event) => setMergeName(event.target.value)}
            />
          </label>
          {mergeError && <Notice error>{mergeError}</Notice>}
          <Action
            type="submit"
            size="lg"
            className="mt-1.5"
            disabled={mergeBusy || !mergeName.trim() || selectedEntries.length < 2}
          >
            {t("finance.subs.merge")}
          </Action>
        </form>
      </Sheet>
    </section>
  );
}

/** Floating pill above the bottom nav while selecting; portalled because the screen wrapper animates. */
function MergeButton({ count, open, onClick }: { count: number; open: boolean; onClick: () => void }) {
  const ready = count >= 2;
  const press = usePress(!ready);
  if (typeof document === "undefined") return null;
  return createPortal(
    <div
      data-fin=""
      className="pointer-events-none stick-bottom fixed inset-x-0 bottom-[calc(100px+env(safe-area-inset-bottom))] z-40 flex justify-center px-4 font-fin-sans"
    >
      <button
        type="button"
        aria-haspopup="dialog"
        aria-expanded={open}
        disabled={!ready}
        onClick={onClick}
        {...mergePress(press, {})}
        className={cx(
          "fin-press fin-focus animate-fin-rise pointer-events-auto h-[52px] cursor-pointer rounded-full px-[26px] text-fin-body font-bold shadow-fin-float disabled:cursor-not-allowed",
          ready ? "bg-fin-accent text-fin-accent-ink" : "bg-fin-line text-fin-subtle",
        )}
      >
        {ready
          ? t("finance.subs.mergeCount", { count: String(count) })
          : t("finance.subs.selectMore", { count: String(2 - count) })}
      </button>
    </div>,
    document.body,
  );
}
