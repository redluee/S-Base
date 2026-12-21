"use client";

import Link from "next/link";
import { useMemo, useState } from "react";
import type { NotesItemOf } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { Sheet } from "./sheet";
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
    <Sheet title={t("notes.topicPicker.title")} onClose={onClose} className="md:max-w-md">
        {topics.length === 0 ? <p className="mb-3 text-sm text-muted-foreground">{t("notes.topicPicker.empty")}</p> : null}
        <ul className="mb-3 space-y-1">
          {topics.map((topic) => (
            <li key={topic.id} className="flex items-center gap-2">
              <Chip active={selected.includes(topic.id)} onClick={() => store.update(entry, { data: { topics: toggleTopic(selected, topic.id) } })} className="flex-1">
                {topic.data.name}
              </Chip>
              <Link href={`/notes/topic/${topic.id}`} className="grid min-h-11 place-items-center px-3 text-xs text-muted-foreground hover:text-foreground focus-visible:outline-2 focus-visible:outline-brand">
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
          <button type="submit" disabled={!name.trim()} className="min-h-11 rounded-lg bg-foreground/[0.08] px-3 text-sm disabled:opacity-50 focus-visible:outline-2 focus-visible:outline-brand">
            {t("notes.topicPicker.add")}
          </button>
        </form>
    </Sheet>
  );
}
