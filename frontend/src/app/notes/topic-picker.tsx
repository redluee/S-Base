"use client";

import Link from "next/link";
import { useMemo, useState } from "react";
import type { NotesItemOf } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { useStore } from "./store-context";
import { activeTopics, findTopicByName, toggleTopic } from "./topic-helpers";
import { Chip } from "./ui";

export function TopicPicker({ entry, onClose }: { entry: NotesItemOf<"entry">; onClose: () => void }) {
  const store = useStore();
  const [name, setName] = useState("");
  const topics = useMemo(() => activeTopics(store.items.values()), [store.items]);
  const selected = entry.data.topics ?? [];
  const add = () => {
    const trimmed = name.trim();
    if (!trimmed) return;
    const topic = findTopicByName(topics, trimmed) ?? store.create({ type: "topic", data: { name: trimmed } });
    if (!selected.includes(topic.id)) store.update(entry, { data: { topics: [...selected, topic.id] } });
    setName("");
  };
  return (
    <div className="fixed inset-0 z-50 flex items-end bg-black/70 md:items-center md:justify-center" role="dialog" aria-modal="true" aria-label={t("notes.topicPicker.title")}>
      <div className="max-h-[85vh] w-full overflow-y-auto rounded-t-2xl border border-border bg-background p-4 pb-[calc(16px+env(safe-area-inset-bottom))] md:max-w-md md:rounded-2xl">
        <div className="mb-3 flex items-center justify-between">
          <h2 className="font-medium">{t("notes.topicPicker.title")}</h2>
          <button type="button" onClick={onClose} className="min-h-11 px-3 text-sm text-muted-foreground">
            {t("notes.close")}
          </button>
        </div>
        {topics.length === 0 ? <p className="mb-3 text-sm text-muted-foreground">{t("notes.topicPicker.empty")}</p> : null}
        <ul className="mb-3 space-y-1">
          {topics.map((topic) => (
            <li key={topic.id} className="flex items-center gap-2">
              <Chip active={selected.includes(topic.id)} onClick={() => store.update(entry, { data: { topics: toggleTopic(selected, topic.id) } })} className="flex-1">
                {topic.data.name}
              </Chip>
              <Link href={`/notes/topic/${topic.id}`} className="grid min-h-11 place-items-center px-3 text-xs text-muted-foreground hover:text-foreground">
                {t("notes.topicPicker.open")}
              </Link>
            </li>
          ))}
        </ul>
        <form
          onSubmit={(e) => {
            e.preventDefault();
            add();
          }}
          className="flex gap-2"
        >
          <input
            value={name}
            onChange={(e) => setName(e.target.value)}
            aria-label={t("notes.topicPicker.new")}
            placeholder={t("notes.topicPicker.new")}
            className="min-h-11 min-w-0 flex-1 rounded-lg bg-foreground/[0.06] px-3 text-sm"
          />
          <button type="submit" disabled={!name.trim()} className="min-h-11 rounded-lg bg-foreground/[0.08] px-3 text-sm disabled:opacity-50">
            {t("notes.topicPicker.add")}
          </button>
        </form>
      </div>
    </div>
  );
}
