"use client";

import Link from "next/link";
import { useState } from "react";
import { t } from "@/lib/lang";
import { field } from "./spaces-projects";
import type { SpaceRow } from "./spaces-helpers";
import { ContextDot, SectionTitle } from "./ui";

interface Props {
  title: string;
  placeholder: string;
  hrefBase: string;
  rows: SpaceRow[];
  onCreate: (name: string) => void;
}

export function NamedSection({ title, placeholder, hrefBase, rows, onCreate }: Props) {
  const [name, setName] = useState("");
  return (
    <section className="flex flex-col gap-2">
      <SectionTitle>{title}</SectionTitle>
      <form
        className="flex gap-2"
        onSubmit={(e) => {
          e.preventDefault();
          const clean = name.trim();
          if (!clean) return;
          onCreate(clean);
          setName("");
        }}
      >
        <input className={field} placeholder={placeholder} aria-label={placeholder} value={name} onChange={(e) => setName(e.target.value)} />
        <button type="submit" className="min-h-11 shrink-0 rounded-lg bg-foreground/[0.08] px-4 text-sm focus-visible:outline-2 focus-visible:outline-brand">
          {t("notes.spaces.add")}
        </button>
      </form>
      {rows.length === 0 ? <p className="text-sm text-muted-foreground">{t("notes.spaces.noneYet")}</p> : null}
      <ul className="flex flex-col gap-1">
        {rows.map((row) => (
          <li key={row.id}>
            <Link href={`${hrefBase}/${row.id}`} className="flex min-h-11 items-center gap-2 rounded-xl bg-card px-3 text-sm focus-visible:outline-2 focus-visible:outline-brand">
              <span className="flex shrink-0 gap-1">
                {row.contexts.map((c) => (
                  <ContextDot key={c ?? "none"} context={c} />
                ))}
              </span>
              <span className="min-w-0 flex-1 truncate">{row.name || t("notes.spaces.untitled")}</span>
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}
