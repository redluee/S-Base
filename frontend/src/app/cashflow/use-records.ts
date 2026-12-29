"use client";

import { useState } from "react";
import { useConfirm } from "@/components/ui/confirm-dialog";
import { useActionError } from "@/lib/use-action-error";
import { useServerState } from "@/lib/use-server-state";

interface RecordsApi<T, Input> {
  create: (input: Input) => Promise<T>;
  update: (id: number, input: Input) => Promise<T>;
  delete: (id: number) => Promise<unknown>;
}

/** The state of a page that lists records and edits them in place: one open form at a time, asks before it deletes. */
export function useRecords<T extends { id: number }, Input>(initialItems: T[], api: RecordsApi<T, Input>, deleteQuestion: string) {
  const { error, report, clear } = useActionError();
  const { confirm, dialog } = useConfirm();
  const [items, setItems] = useServerState<T[]>(initialItems);
  const [form, setForm] = useState<"new" | number | null>(null);
  const [saving, setSaving] = useState(false);
  const [deletingId, setDeletingId] = useState<number | null>(null);

  function open(target: "new" | number) {
    clear();
    setForm(target);
  }

  async function save(input: Input) {
    clear();
    setSaving(true);
    try {
      if (typeof form === "number") {
        const updated = await api.update(form, input);
        setItems((current) => current.map((item) => (item.id === form ? updated : item)));
      } else {
        const created = await api.create(input);
        setItems((current) => [...current, created]);
      }
      setForm(null);
    } catch (err) {
      report(err, "cashflow.actionFailed");
    } finally {
      setSaving(false);
    }
  }

  async function remove(id: number) {
    if (!(await confirm(deleteQuestion))) return;
    clear();
    setDeletingId(id);
    try {
      await api.delete(id);
      setItems((current) => current.filter((item) => item.id !== id));
    } catch (err) {
      report(err, "cashflow.actionFailed");
    } finally {
      setDeletingId(null);
    }
  }

  return { items, form, open, close: () => setForm(null), save, saving, remove, deletingId, error, dialog };
}
