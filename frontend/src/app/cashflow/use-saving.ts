"use client";

import { useState } from "react";
import { useActionError } from "@/lib/use-action-error";

/** Runs one save at a time and keeps its message, for a form in a window. */
export function useSaving() {
  const { error, report, clear } = useActionError();
  const [saving, setSaving] = useState(false);

  async function run(action: () => Promise<void>) {
    if (saving) return;
    clear();
    setSaving(true);
    try {
      await action();
    } catch (err) {
      report(err, "cashflow.actionFailed");
    } finally {
      setSaving(false);
    }
  }

  return { saving, error, run };
}
