"use client";

import { ArrowUpRight, CornerDownLeft, Search } from "lucide-react";
import { useRouter } from "next/navigation";
import { type KeyboardEvent, useEffect, useMemo, useRef, useState, useSyncExternalStore } from "react";
import { ModuleBadge } from "@/components/module-icon";
import { ModalOverlay } from "@/components/ui/modal-overlay";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { headerControl } from "./header-control";
import { type Command, commandsFor, filterCommands } from "./shortcuts";

const noSubscription = () => () => {};
const isApple = () => /mac|iphone|ipad/i.test(navigator.userAgent);

/** Search button plus the ⌘K / Ctrl K menu that opens any module, or a page inside one, by typing. */
export function CommandMenu({ userModules }: { userModules: string[] }) {
  const [open, setOpen] = useState(false);
  const apple = useSyncExternalStore(noSubscription, isApple, () => false);

  useEffect(() => {
    function handleKey(event: globalThis.KeyboardEvent) {
      if (event.key.toLowerCase() !== "k" || !(event.metaKey || event.ctrlKey) || event.altKey || event.shiftKey) return;
      event.preventDefault();
      setOpen((current) => !current);
    }
    window.addEventListener("keydown", handleKey);
    return () => window.removeEventListener("keydown", handleKey);
  }, []);

  return (
    <>
      <button
        type="button"
        onClick={() => setOpen(true)}
        aria-label={t("dashboard.search.open")}
        aria-keyshortcuts="Meta+K Control+K"
        className={cn(headerControl, "w-11 justify-center gap-2.5 sm:w-auto sm:pr-2.5 sm:pl-4")}
      >
        <Search className="size-4.5 sm:size-4" aria-hidden="true" />
        <span className="hidden text-[0.8125rem] sm:inline lg:pr-10">{t("Search")}</span>
        <kbd className="hidden rounded-md bg-white/10 px-1.5 py-1 font-sans text-[11px] leading-none text-muted-foreground sm:inline">
          {apple ? "⌘K" : "Ctrl K"}
        </kbd>
      </button>
      <ModalOverlay
        open={open}
        onClose={() => setOpen(false)}
        label={t("dashboard.search.open")}
        className="items-start pt-[max(1rem,12dvh)]"
        popupClassName="w-full max-w-xl overflow-hidden rounded-2xl bg-popover ring-1 ring-foreground/10 shadow-2xl animate-in fade-in zoom-in-95 slide-in-from-top-2 duration-150"
      >
        <CommandList userModules={userModules} onClose={() => setOpen(false)} />
      </ModalOverlay>
    </>
  );
}

function CommandList({ userModules, onClose }: { userModules: string[]; onClose: () => void }) {
  const router = useRouter();
  const [query, setQuery] = useState("");
  const [selected, setSelected] = useState(0);
  const list = useRef<HTMLDivElement>(null);
  const commands = useMemo(() => commandsFor(userModules), [userModules]);
  const results = useMemo(() => filterCommands(commands, query), [commands, query]);

  function run(command: Command) {
    onClose();
    if (command.external) window.open(command.href, "_blank", "noopener,noreferrer");
    else router.push(command.href);
  }

  function select(index: number) {
    if (results.length === 0) return;
    const next = (index + results.length) % results.length;
    setSelected(next);
    list.current?.children[next]?.scrollIntoView({ block: "nearest" });
  }

  function handleKey(event: KeyboardEvent) {
    if (event.nativeEvent.isComposing) return;
    if (event.key === "ArrowDown") select(selected + 1);
    else if (event.key === "ArrowUp") select(selected - 1);
    else if (event.key === "Enter" && results[selected]) run(results[selected]);
    else return;
    event.preventDefault();
  }

  return (
    <>
      <div className="flex items-center gap-3 border-b border-border px-4">
        <Search className="size-4.5 shrink-0 text-muted-foreground" aria-hidden="true" />
        <input
          autoFocus
          role="combobox"
          aria-expanded
          aria-controls="dashboard-commands"
          aria-activedescendant={results[selected] ? `dashboard-command-${selected}` : undefined}
          aria-label={t("dashboard.search.placeholder")}
          placeholder={t("dashboard.search.placeholder")}
          value={query}
          onChange={(event) => {
            setQuery(event.target.value);
            setSelected(0);
          }}
          onKeyDown={handleKey}
          autoComplete="off"
          spellCheck={false}
          className="h-14 min-w-0 flex-1 bg-transparent text-base outline-none placeholder:text-muted-foreground"
        />
      </div>
      <div ref={list} id="dashboard-commands" role="listbox" aria-label={t("dashboard.search.results")} className="max-h-[min(26rem,60dvh)] overflow-y-auto overscroll-contain p-2">
        {results.map((command, index) => (
          <div
            key={command.id}
            id={`dashboard-command-${index}`}
            role="option"
            aria-selected={index === selected}
            onClick={() => run(command)}
            onMouseMove={() => setSelected(index)}
            className={cn("flex min-h-13 cursor-pointer items-center gap-3 rounded-xl px-2.5", index === selected && "bg-accent")}
          >
            <ModuleBadge id={command.module.id} size="sm" />
            <span className="min-w-0 flex-1">
              <span className="block truncate text-sm font-medium">{command.label}</span>
              <span className="block truncate text-xs text-muted-foreground">{command.hint}</span>
            </span>
            {command.external ? (
              <ArrowUpRight className="size-4 text-muted-foreground" aria-hidden="true" />
            ) : (
              index === selected && <CornerDownLeft className="hidden size-4 text-muted-foreground sm:block" aria-hidden="true" />
            )}
          </div>
        ))}
      </div>
      {results.length === 0 && (
        <p role="status" className="px-4 pt-4 pb-8 text-center text-sm text-muted-foreground">{t("dashboard.search.empty", { query })}</p>
      )}
    </>
  );
}
