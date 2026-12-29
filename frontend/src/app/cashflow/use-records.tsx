"use client";

import { useRouter } from "next/navigation";
import { useRef, useState } from "react";
import { useConfirm } from "@/components/ui/confirm-dialog";
import { t } from "@/lib/lang";
import { keepPlace } from "@/lib/keep-place";
import { useActionError } from "@/lib/use-action-error";
import { useServerState } from "@/lib/use-server-state";
import { catchFocus } from "./catch-focus";
import { pageTitle } from "./page-header";
import { useToast } from "./toast";
import { useWindowFromAddress } from "./use-window-from-address";

/**
 * The state of a page that lists records. A press on one opens it to read (`opened`); from there it is changed in a form.
 * `?new=1` opens the form for a new one, `?edit=12` the one of number 12. Which one is open is kept here, or by the page
 * itself when that gives `place`.
 */
export function useRecords<T extends { id: number }>(
  initialItems: T[],
  nameOf: (item: T) => string,
  place?: [number | null, (id: number | null) => void],
) {
  const router = useRouter();
  const toast = useToast();
  const actionError = useActionError();
  const { confirm, dialog } = useConfirm();
  const [items, setItems] = useServerState(initialItems);
  const [form, setForm] = useState<{ item?: T } | null>(null);
  const ownPlace = useState<number | null>(null);
  const [openedId, setOpenedId] = place ?? ownPlace;
  const asking = useRef(false);
  // Not under the form that was opened from it; it comes back when that is left without saving.
  const opened = form ? undefined : items.find((known) => known.id === openedId);
  useWindowFromAddress((id) => {
    const item = items.find((known) => known.id === id);
    if (item || id === null) setForm({ item });
  });

  function saved(item: T) {
    const isNew = !items.some((known) => known.id === item.id);
    setItems((current) => (isNew ? [...current, item] : current.map((known) => (known.id === item.id ? item : known))));
    setForm(null);
    setOpenedId(null);
    // Counts and totals on this page and the others come from the server.
    keepPlace();
    router.refresh();
    toast(t(isNew ? "cashflow.toast.added" : "cashflow.toast.saved", { name: nameOf(item) }));
  }

  async function remove(item: T, run: () => Promise<unknown>) {
    try {
      await run();
      setItems((current) => current.filter((known) => known.id !== item.id));
      catchFocus(pageTitle);
      keepPlace();
      router.refresh();
      toast(t("cashflow.toast.deleted", { name: nameOf(item) }));
    } catch (err) {
      actionError.report(err, "cashflow.actionFailed");
    }
  }

  async function askRemove(item: T, question: { title: string; description?: string }, run: () => Promise<unknown>) {
    asking.current = true;
    const sure = await confirm(question.title, { description: question.description, confirmLabel: t("Verwijderen") });
    asking.current = false;
    if (sure) await remove(item, run);
  }

  return {
    items,
    opened,
    open: (item: T) => setOpenedId(item.id),
    // The back button asks this too, and must not take away the record under a question.
    closeOpened: () => {
      if (!asking.current) setOpenedId(null);
    },
    form,
    edit: (item?: T) => setForm({ item }),
    close: () => setForm(null),
    saved,
    remove,
    askRemove,
    dialog,
    actionError,
  };
}
