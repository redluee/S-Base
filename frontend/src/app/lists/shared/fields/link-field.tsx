"use client";

import { useEffect, useRef, useState } from "react";
import { ExternalLink, LoaderCircle, Sparkles } from "lucide-react";
import { LIST_URL_MAX, normalizeUrl } from "@backend/shared/lists";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { useLists } from "../../lists-context";
import { domainOf } from "../parsers";

interface LinkFieldProps {
  id: string;
  url: string | null;
  onSave: (url: string | null) => void;
  className?: string;
}

export function LinkField({ id, url, onSave, className }: LinkFieldProps) {
  const { actions, busy, offline } = useLists();
  const [draft, setDraft] = useState(url ?? "");
  const [invalid, setInvalid] = useState(false);
  const focused = useRef(false);
  const loading = busy.has(id);

  useEffect(() => {
    if (!focused.current) setDraft(url ?? "");
  }, [url]);

  const commit = () => {
    const raw = draft.trim();
    if (!raw) {
      setInvalid(false);
      if (url !== null) onSave(null);
      return;
    }
    const normalized = normalizeUrl(raw);
    setInvalid(normalized === null);
    if (normalized && normalized !== url) onSave(normalized);
    if (normalized) setDraft(normalized);
  };

  const domain = domainOf(url);
  return (
    <div className={cn("flex flex-col gap-1", className)}>
      <div className="flex items-center gap-1">
        <input
          type="url"
          inputMode="url"
          value={draft}
          maxLength={LIST_URL_MAX}
          placeholder={t("lists.link.placeholder")}
          aria-label={t("lists.link.label")}
          aria-invalid={invalid}
          autoComplete="off"
          onFocus={() => (focused.current = true)}
          onChange={(e) => setDraft(e.target.value)}
          onBlur={() => {
            focused.current = false;
            commit();
          }}
          onKeyDown={(e) => {
            if (e.key !== "Enter") return;
            e.preventDefault();
            e.currentTarget.blur();
          }}
          className="min-h-11 min-w-0 flex-1 rounded-lg bg-foreground/[0.06] px-3 text-sm text-foreground outline-none placeholder:text-muted-foreground focus-visible:outline-2 focus-visible:outline-brand"
        />
        {url && (
          <a
            href={url}
            target="_blank"
            rel="noopener noreferrer"
            aria-label={t("lists.link.open", { domain: domain ?? url })}
            className="flex size-11 shrink-0 items-center justify-center rounded-full text-muted-foreground hover:text-foreground focus-visible:outline-2 focus-visible:outline-brand"
          >
            <ExternalLink className="size-5" aria-hidden="true" />
          </a>
        )}
        {url && (
          <button
            type="button"
            disabled={loading || offline}
            onClick={() => void actions.preview(id)}
            aria-label={t("lists.link.preview")}
            title={offline ? t("lists.needsConnection") : t("lists.link.preview")}
            className="flex size-11 shrink-0 items-center justify-center rounded-full text-muted-foreground hover:text-foreground focus-visible:outline-2 focus-visible:outline-brand disabled:opacity-40"
          >
            {loading ? <LoaderCircle className="size-5 animate-spin" aria-hidden="true" /> : <Sparkles className="size-5" aria-hidden="true" />}
          </button>
        )}
      </div>
      {invalid && (
        <p role="alert" className="px-1 text-xs text-destructive">
          {t("lists.link.invalid")}
        </p>
      )}
    </div>
  );
}
