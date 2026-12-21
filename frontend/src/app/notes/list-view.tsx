"use client";

import { ArrowLeft, Circle, CircleCheck, ExternalLink } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useMemo, useState } from "react";
import { LIST_KINDS, type ListKind, type NotesItemOf } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { normalizeUrl, splitListItems } from "./spaces-helpers";
import { field } from "./spaces-projects";
import { useStore } from "./store-context";

type ListItem = NotesItemOf<"listItem">;

function ItemRow({ item }: { item: ListItem }) {
  const store = useStore();
  const done = item.data.doneAt !== null;
  const link = item.data.attachment?.url;
  return (
    <li className="flex items-center gap-1 rounded-xl bg-card pr-1 text-sm">
      <button
        type="button"
        aria-label={done ? t("notes.list.uncheck") : t("notes.list.check")}
        onClick={() => store.update(item, { data: { doneAt: done ? null : Date.now() } })}
        className="grid size-11 shrink-0 place-items-center focus-visible:outline-2 focus-visible:outline-brand"
      >
        {done ? <CircleCheck className="size-5 text-brand" /> : <Circle className="size-5 text-muted-foreground" />}
      </button>
      <span className={`min-w-0 flex-1 break-words py-2 ${done ? "text-muted-foreground line-through" : ""}`}>
        {item.data.text}
        {item.data.forWhom ? <span className="ml-2 text-xs text-muted-foreground">{t("notes.list.forLabel", { name: item.data.forWhom })}</span> : null}
      </span>
      {link ? (
        <a href={link} target="_blank" rel="noopener noreferrer" aria-label={t("notes.list.openLink")} className="grid size-11 shrink-0 place-items-center text-muted-foreground focus-visible:outline-2 focus-visible:outline-brand">
          <ExternalLink className="size-4" />
        </a>
      ) : null}
    </li>
  );
}

function QuickAdd({ list, wishlist }: { list: NotesItemOf<"list">; wishlist: boolean }) {
  const store = useStore();
  const [text, setText] = useState("");
  const [forWhom, setForWhom] = useState("");
  const [link, setLink] = useState("");
  const submit = () => {
    const clean = text.trim();
    if (!clean) return;
    const url = normalizeUrl(link);
    store.create({
      type: "listItem",
      context: list.context,
      subcategory: list.subcategory,
      private: list.private,
      data: {
        text: clean,
        listId: list.id,
        attachment: url ? { kind: "link", url } : null,
        forWhom: wishlist && forWhom.trim() ? forWhom.trim() : null,
        projectId: null,
        doneAt: null,
        sourceEntryId: null,
      },
    });
    setText("");
    setLink("");
  };
  return (
    <form
      className="flex flex-col gap-2 rounded-xl bg-card p-3"
      onSubmit={(e) => {
        e.preventDefault();
        submit();
      }}
    >
      <div className="flex gap-2">
        <input className={field} placeholder={t("notes.list.add")} aria-label={t("notes.list.add")} value={text} onChange={(e) => setText(e.target.value)} />
        <button type="submit" className="min-h-11 shrink-0 rounded-lg bg-brand px-4 text-sm font-medium text-black focus-visible:outline-2 focus-visible:outline-brand">
          {t("notes.list.addButton")}
        </button>
      </div>
      <div className={`grid gap-2 ${wishlist ? "sm:grid-cols-2" : ""}`}>
        {wishlist ? <input className={field} placeholder={t("notes.list.forWhom")} aria-label={t("notes.list.forWhom")} value={forWhom} onChange={(e) => setForWhom(e.target.value)} /> : null}
        <input className={field} inputMode="url" placeholder={t("notes.list.link")} aria-label={t("notes.list.link")} value={link} onChange={(e) => setLink(e.target.value)} />
      </div>
    </form>
  );
}

export function ListView({ id }: { id: string }) {
  const store = useStore();
  const router = useRouter();
  const found = store.get(id);
  const { open, done } = useMemo(() => splitListItems(store.items.values(), id), [store.items, id]);
  const [name, setName] = useState<string | null>(null);
  if (!store.ready) return null;
  if (!found || found.type !== "list" || found.deletedAt !== null)
    return <p className="p-6 text-sm text-muted-foreground">{t("notes.list.notFound")}</p>;
  const list = found;

  return (
    <div className="mx-auto flex w-full max-w-3xl flex-col gap-4 px-4 py-4 pb-[calc(96px+env(safe-area-inset-bottom))]">
      <header className="flex items-center gap-2">
        <Link href="/notes?screen=spaces" aria-label={t("notes.list.back")} className="grid size-11 place-items-center rounded-lg hover:bg-foreground/[0.06] focus-visible:outline-2 focus-visible:outline-brand">
          <ArrowLeft className="size-5" />
        </Link>
        <input
          aria-label={t("notes.spaces.name")}
          className="min-h-11 min-w-0 flex-1 bg-transparent font-display text-xl outline-none focus-visible:outline-2 focus-visible:outline-brand"
          value={name ?? list.data.name}
          onChange={(e) => setName(e.target.value)}
          onBlur={() => {
            const clean = (name ?? "").trim();
            if (name !== null && clean && clean !== list.data.name) store.update(list, { data: { name: clean } });
            setName(null);
          }}
        />
        <select
          className="min-h-11 rounded-lg border border-border bg-card px-2 text-sm"
          aria-label={t("notes.list.kind")}
          value={list.data.kind}
          onChange={(e) => store.update(list, { data: { kind: e.target.value as ListKind } })}
        >
          {LIST_KINDS.map((k) => (
            <option key={k} value={k}>
              {t(`notes.list.kind.${k}`)}
            </option>
          ))}
        </select>
      </header>
      <QuickAdd list={list} wishlist={list.data.kind === "wishlist"} />
      {open.length === 0 ? <p className="text-sm text-muted-foreground">{t("notes.list.empty")}</p> : null}
      <ul className="flex flex-col gap-1">
        {open.map((item) => (
          <ItemRow key={item.id} item={item} />
        ))}
      </ul>
      {done.length > 0 ? (
        <details>
          <summary className="flex min-h-11 cursor-pointer items-center text-sm text-muted-foreground focus-visible:outline-2 focus-visible:outline-brand">{t("notes.list.done", { count: String(done.length) })}</summary>
          <ul className="flex flex-col gap-1">
            {done.map((item) => (
              <ItemRow key={item.id} item={item} />
            ))}
          </ul>
        </details>
      ) : null}
      <button
        type="button"
        className="min-h-11 self-start rounded-lg px-3 text-sm text-[#ff4757] hover:bg-foreground/[0.06] focus-visible:outline-2 focus-visible:outline-brand"
        onClick={() => {
          store.remove(list);
          router.push("/notes?screen=spaces");
        }}
      >
        {t("notes.list.delete")}
      </button>
    </div>
  );
}
