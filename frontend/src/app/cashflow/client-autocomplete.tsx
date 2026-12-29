"use client";

import { normalizeSearchString } from "@backend/shared/search";
import { ChevronDown, Plus } from "lucide-react";
import { type CSSProperties, type KeyboardEvent, useEffect, useId, useRef, useState } from "react";
import { createPortal } from "react-dom";
import type { CashflowClient } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { TextInput } from "./field";

const GAP = 4;
const MENU_HEIGHT = 264;

/** Below the field, or above it when the keyboard of a phone leaves no room there. */
function menuPlace(field: HTMLElement): CSSProperties {
  const rect = field.getBoundingClientRect();
  const bottom = window.visualViewport?.height ?? window.innerHeight;
  const below = bottom - rect.bottom - 2 * GAP;
  const above = rect.top - 2 * GAP;
  const place: CSSProperties = { position: "fixed", left: rect.left, width: rect.width };
  if (below >= Math.min(MENU_HEIGHT, above)) return { ...place, top: rect.bottom + GAP, maxHeight: Math.min(MENU_HEIGHT, below) };
  return { ...place, bottom: window.innerHeight - rect.top + GAP, maxHeight: Math.min(MENU_HEIGHT, above) };
}

/** Finds a client by typing, or offers to add the one that is not there yet. Put it in a `Field`. */
export function ClientAutocomplete({ clients, selectedClientId, onSelectClient, onCreate }: {
  clients: CashflowClient[];
  selectedClientId: number | "";
  onSelectClient: (client: CashflowClient | null) => void;
  onCreate: (name: string) => void;
}) {
  // What is being typed; null shows the chosen client and offers all of them.
  const [typed, setTyped] = useState<string | null>(null);
  const [open, setOpen] = useState(false);
  const [active, setActive] = useState(-1);
  const [place, setPlace] = useState<CSSProperties>({});
  const field = useRef<HTMLSpanElement>(null);
  const listId = useId();

  const selected = clients.find((client) => client.id === Number(selectedClientId));
  const search = normalizeSearchString(typed ?? "");
  const found = search ? clients.filter((client) => normalizeSearchString(client.name).includes(search)) : clients;
  // The last option adds a client; its position is the number of clients that were found.
  const optionCount = found.length + 1;

  useEffect(() => {
    if (!open) return;
    const update = () => field.current && setPlace(menuPlace(field.current));
    update();
    window.addEventListener("scroll", update, true);
    window.addEventListener("resize", update);
    window.visualViewport?.addEventListener("resize", update);
    return () => {
      window.removeEventListener("scroll", update, true);
      window.removeEventListener("resize", update);
      window.visualViewport?.removeEventListener("resize", update);
    };
  }, [open]);

  function close() {
    setOpen(false);
    setTyped(null);
    setActive(-1);
  }

  function choose(index: number) {
    const name = typed?.trim() ?? "";
    close();
    if (index < found.length) onSelectClient(found[index]);
    else onCreate(name);
  }

  function onKeyDown(event: KeyboardEvent) {
    if (event.key === "ArrowDown" || event.key === "ArrowUp") {
      event.preventDefault();
      const step = event.key === "ArrowDown" ? 1 : -1;
      const next = active === -1 && step === -1 ? optionCount - 1 : (active + step + optionCount) % optionCount;
      setActive(next);
      setOpen(true);
      document.getElementById(`${listId}-${next}`)?.scrollIntoView({ block: "nearest" });
    } else if (event.key === "Enter" && open) {
      event.preventDefault();
      if (active >= 0) choose(active);
      else if (typed?.trim()) choose(0);
      else close();
    } else if (event.key === "Escape" && open) {
      event.stopPropagation();
      close();
    }
  }

  const option = (index: number) => ({
    id: `${listId}-${index}`,
    role: "option",
    "aria-selected": index === active,
    onClick: () => choose(index),
    onMouseEnter: () => setActive(index),
    className: cn(
      "flex min-h-11 cursor-pointer items-center gap-3 rounded-lg px-3 py-2 text-sm text-foreground sm:min-h-9 pointer-coarse:min-h-11",
      index === active && "bg-secondary",
    ),
  });

  return (
    <span ref={field} className="relative block">
      <TextInput
        value={typed ?? selected?.name ?? ""}
        role="combobox"
        autoComplete="off"
        aria-autocomplete="list"
        aria-expanded={open}
        aria-controls={open ? listId : undefined}
        aria-activedescendant={open && active >= 0 ? `${listId}-${active}` : undefined}
        placeholder={t("Zoek of selecteer klant")}
        className="pr-9"
        onChange={(event) => {
          setTyped(event.target.value);
          setOpen(true);
          setActive(-1);
          if (!event.target.value.trim()) onSelectClient(null);
        }}
        // Not on focus: that also comes back by itself after a window or a save, and would cover the message under the field.
        onClick={() => setOpen(true)}
        onBlur={close}
        onKeyDown={onKeyDown}
      />
      <ChevronDown
        className="pointer-events-none absolute top-1/2 right-3 size-4 -translate-y-1/2 text-muted-foreground"
        aria-hidden="true"
      />
      {open &&
        createPortal(
          <div
            id={listId}
            role="listbox"
            aria-label={t("Klanten")}
            style={place}
            // Keeps the focus in the field, so a press on an option is not taken for leaving it.
            onMouseDown={(event) => event.preventDefault()}
            className="z-[60] overflow-y-auto overscroll-contain rounded-xl bg-popover p-1 ring-1 ring-foreground/15"
          >
            {found.map((client, index) => (
              <div key={client.id} {...option(index)}>
                <span className="min-w-0 flex-1 wrap-anywhere">{client.name}</span>
              </div>
            ))}
            <div {...option(found.length)}>
              <Plus className="size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
              <span className="min-w-0 wrap-anywhere">
                {typed?.trim() ? t("cashflow.addClientNamed", { name: typed.trim() }) : t("Nieuwe klant")}
              </span>
            </div>
          </div>,
          document.body,
        )}
    </span>
  );
}
