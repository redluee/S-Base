import type { NotesItemOf } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { findToTryList, questionFromEntry, toTryFromEntry } from "./action-helpers";
import type { NotesStore } from "./store-types";

type Entry = NotesItemOf<"entry">;

const inherit = (entry: Entry) => ({ context: entry.context, subcategory: entry.subcategory, private: entry.private });

export function entryToQuestion(store: NotesStore, entry: Entry): NotesItemOf<"question"> {
  return store.create({ type: "question", ...inherit(entry), data: questionFromEntry(entry, Date.now()) });
}

export function entryToToTry(store: NotesStore, entry: Entry): NotesItemOf<"listItem"> {
  const list =
    findToTryList(store.items.values()) ??
    store.create({ type: "list", ...inherit(entry), data: { name: t("notes.entry.toTryListName"), kind: "toTry" } });
  return store.create({ type: "listItem", ...inherit(entry), data: toTryFromEntry(entry, list.id) });
}
