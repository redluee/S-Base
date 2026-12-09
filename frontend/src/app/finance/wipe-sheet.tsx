"use client";

import { useEffect, useRef, useState, type KeyboardEvent, type PointerEvent } from "react";
import { t } from "@/lib/lang";
import { formatCount } from "./lib/finance-format";
import { holdProgress, matchesConfirmWord, WIPE_HOLD_MS } from "./lib/finance-settings";
import { ShapeIcon } from "./shapes";
import { Sheet } from "./sheet";
import { cx, errorText, fieldLabelClass, inputClass } from "./ui";

/** "Delete all data" sheet: type the confirm word, then press and hold for two seconds. */
export function WipeSheet({
  open,
  onClose,
  onWiped,
  counts,
  wipe,
}: {
  open: boolean;
  onClose: () => void;
  onWiped: () => void;
  counts: { accounts: number; balances: number; subscriptions: number };
  wipe: () => Promise<void>;
}) {
  const word = t("finance.settings.confirmWord");
  const [text, setText] = useState("");
  const [progress, setProgress] = useState(0);
  const [holding, setHolding] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [error, setError] = useState("");
  const start = useRef<number | null>(null);
  const frame = useRef(0);
  const typed = matchesConfirmWord(text, word);
  const enabled = typed && !deleting;

  useEffect(() => () => cancelAnimationFrame(frame.current), []);

  function close() {
    if (deleting) return;
    stop();
    onClose();
    setText("");
    setError("");
  }

  async function finish() {
    start.current = null;
    setHolding(false);
    setDeleting(true);
    setError("");
    try {
      await wipe();
      setText("");
      onClose();
      onWiped();
    } catch (failure) {
      setError(errorText(failure));
    } finally {
      setDeleting(false);
      setProgress(0);
    }
  }

  function tick() {
    const value = holdProgress(start.current, performance.now(), WIPE_HOLD_MS);
    setProgress(value);
    if (value >= 1) void finish();
    else frame.current = requestAnimationFrame(tick);
  }

  function begin() {
    if (!enabled || start.current !== null) return;
    start.current = performance.now();
    setHolding(true);
    setError("");
    frame.current = requestAnimationFrame(tick);
  }

  function stop() {
    if (start.current === null) return;
    cancelAnimationFrame(frame.current);
    start.current = null;
    setHolding(false);
    setProgress(0);
  }

  const label = deleting
    ? t("finance.settings.wipe.deleting")
    : !typed
      ? t("finance.settings.wipe.typeFirst", { word })
      : holding
        ? t("finance.settings.wipe.holding")
        : t("finance.settings.wipe.hold");

  return (
    <Sheet
      open={open}
      onClose={close}
      title={t("finance.settings.wipe.title")}
      caption={t("finance.settings.wipe.caption")}
      icon={<ShapeIcon shape="triangle" className="size-7 text-fin-danger" />}
    >
      <div className="flex flex-col gap-4">
        <p className="text-fin-body text-fin-soft">
          {t("finance.settings.wipe.intro", {
            accounts: formatCount(counts.accounts),
            balances: formatCount(counts.balances),
            subscriptions: formatCount(counts.subscriptions),
          })}
        </p>
        <label className={fieldLabelClass}>
          {t("finance.settings.wipe.confirmLabel", { word })}
          <input
            type="text"
            value={text}
            disabled={deleting}
            autoComplete="off"
            autoCapitalize="characters"
            spellCheck={false}
            onChange={(event) => setText(event.target.value)}
            className={cx(inputClass, "font-bold tracking-[0.12em]")}
          />
        </label>
        <button
          type="button"
          disabled={!enabled}
          aria-describedby="fin-wipe-help"
          onPointerDown={(event: PointerEvent<HTMLButtonElement>) => {
            if (event.button !== 0) return;
            try {
              event.currentTarget.setPointerCapture(event.pointerId);
            } catch {}
            begin();
          }}
          onPointerUp={stop}
          onPointerLeave={stop}
          onPointerCancel={stop}
          onKeyDown={(event: KeyboardEvent<HTMLButtonElement>) => {
            if (event.key !== " " && event.key !== "Enter") return;
            event.preventDefault();
            if (!event.repeat) begin();
          }}
          onKeyUp={(event: KeyboardEvent<HTMLButtonElement>) => {
            if (event.key === " " || event.key === "Enter") stop();
          }}
          onBlur={stop}
          onContextMenu={(event) => event.preventDefault()}
          className={cx(
            "fin-focus relative h-14 cursor-pointer touch-none overflow-hidden rounded-full bg-fin-danger-bg text-base font-bold text-fin-danger select-none [-webkit-touch-callout:none] [transition:opacity_200ms_ease,scale_450ms_var(--ease-fin-press)] disabled:cursor-not-allowed",
            enabled || deleting ? "opacity-100" : "opacity-40",
            holding && "scale-[0.97]",
          )}
        >
          <span
            aria-hidden="true"
            data-fin-motion-keep=""
            style={{ width: `${(deleting ? 1 : progress) * 100}%` }}
            className={cx(
              "absolute inset-y-0 left-0 bg-fin-danger/30",
              !holding && "transition-[width] duration-420 ease-[cubic-bezier(0.34,1.4,0.64,1)]",
            )}
          />
          <span className="relative">{label}</span>
        </button>
        <p id="fin-wipe-help" className="-mt-1.5 text-center text-fin-meta text-fin-muted">
          {t("finance.settings.wipe.holdHelp")}
        </p>
        {error && (
          <p role="alert" className="rounded-fin-tile bg-fin-danger-bg px-4 py-3 text-sm text-fin-danger-fg">
            {error}
          </p>
        )}
      </div>
    </Sheet>
  );
}
