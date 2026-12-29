"use client";

import { normalizeSearchString } from "@backend/shared/search";
import { useEffect, useId, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { Input } from "@/components/ui/input";
import type { CashflowClient } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";

export function ClientAutocomplete({
  clients,
  selectedClientId,
  onSelectClient,
  placeholder = t("Selecteer klant"),
  className,
}: {
  clients: CashflowClient[];
  selectedClientId: number | string;
  onSelectClient: (client: CashflowClient | null) => void;
  placeholder?: string;
  className?: string;
}) {
  // What is being typed; null shows the chosen client and offers all of them.
  const [typed, setTyped] = useState<string | null>(null);
  const [open, setOpen] = useState(false);
  const [activeIndex, setActiveIndex] = useState(-1);
  const [menuStyle, setMenuStyle] = useState<React.CSSProperties>({});
  const inputRef = useRef<HTMLInputElement>(null);
  const listId = useId();

  const selected = clients.find((c) => c.id === Number(selectedClientId));
  const filteredClients = typed ? clients.filter((c) => normalizeSearchString(c.name).includes(normalizeSearchString(typed))) : clients;
  const showing = open && filteredClients.length > 0;

  useEffect(() => {
    if (!open || !inputRef.current) return;
    function updatePosition() {
      if (!inputRef.current) return;
      const rect = inputRef.current.getBoundingClientRect();
      setMenuStyle({
        position: "fixed",
        left: rect.left,
        top: rect.bottom + 4,
        width: rect.width,
      });
    }
    updatePosition();
    window.addEventListener("scroll", updatePosition, true);
    window.addEventListener("resize", updatePosition);
    return () => {
      window.removeEventListener("scroll", updatePosition, true);
      window.removeEventListener("resize", updatePosition);
    };
  }, [open]);

  function close() {
    setOpen(false);
    setTyped(null);
    setActiveIndex(-1);
  }

  function handleSelect(client: CashflowClient) {
    onSelectClient(client);
    close();
  }

  function handleKeyDown(e: React.KeyboardEvent) {
    if (!open) {
      if (e.key === "ArrowDown" && filteredClients.length > 0) {
        setOpen(true);
        setActiveIndex(0);
        e.preventDefault();
      }
      return;
    }

    switch (e.key) {
      case "ArrowDown":
        e.preventDefault();
        setActiveIndex((prev) => (prev < filteredClients.length - 1 ? prev + 1 : 0));
        break;
      case "ArrowUp":
        e.preventDefault();
        setActiveIndex((prev) => (prev > 0 ? prev - 1 : filteredClients.length - 1));
        break;
      case "Enter":
        e.preventDefault();
        if (activeIndex >= 0 && activeIndex < filteredClients.length) {
          handleSelect(filteredClients[activeIndex]);
        } else if (typed?.trim() && filteredClients.length > 0) {
          handleSelect(filteredClients[0]);
        } else {
          close();
        }
        break;
      case "Escape":
        e.stopPropagation();
        close();
        break;
    }
  }

  return (
    <div className="relative">
      <Input
        ref={inputRef}
        value={typed ?? selected?.name ?? ""}
        role="combobox"
        autoComplete="off"
        aria-autocomplete="list"
        aria-expanded={showing}
        aria-controls={showing ? listId : undefined}
        aria-activedescendant={showing && activeIndex >= 0 ? `${listId}-${activeIndex}` : undefined}
        onChange={(e) => {
          setTyped(e.target.value);
          setOpen(true);
          setActiveIndex(-1);
          if (!e.target.value.trim()) onSelectClient(null);
        }}
        onFocus={() => setOpen(true)}
        onClick={() => setOpen(true)}
        onBlur={close}
        onKeyDown={handleKeyDown}
        placeholder={placeholder}
        className={cn(
          "w-full text-sm leading-none bg-zinc-800 border border-zinc-700 rounded-lg px-3 text-white focus:outline-none focus:border-blue-500",
          className
        )}
      />
      {showing &&
        createPortal(
          <div
            id={listId}
            role="listbox"
            aria-label={placeholder}
            style={menuStyle}
            onMouseDown={(e) => e.preventDefault()}
            className="z-50 max-h-48 overflow-y-auto rounded-lg border border-zinc-700 bg-zinc-900 text-white shadow-xl"
          >
            {filteredClients.map((client, i) => (
              <button
                key={client.id}
                id={`${listId}-${i}`}
                type="button"
                role="option"
                aria-selected={i === activeIndex}
                tabIndex={-1}
                onClick={() => handleSelect(client)}
                onMouseEnter={() => setActiveIndex(i)}
                className={`flex min-h-11 w-full items-center justify-between gap-3 px-3 py-2 text-left text-sm transition-colors cursor-pointer ${
                  i === activeIndex
                    ? "bg-zinc-800 text-blue-400"
                    : "text-zinc-200 hover:bg-zinc-800/80"
                }`}
              >
                <span>{client.name}</span>
                {client.email && (
                  <span className="truncate text-xs text-zinc-400">{client.email}</span>
                )}
              </button>
            ))}
          </div>,
          document.body
        )}
    </div>
  );
}
