"use client";

import { Plus } from "lucide-react";
import type { ComponentType, ReactNode } from "react";
import { Button } from "@/components/ui/button";
import { InlineAlert } from "@/components/ui/inline-alert";

/** Header, message and empty state around a list of records that are edited in place. */
export function RecordsPage({ icon: Icon, title, subtitle, addLabel, onAdd, formOpen, empty, emptyText, emptyAction, error, children }: {
  icon: ComponentType<{ className?: string }>;
  title: string;
  subtitle: string;
  addLabel: string;
  onAdd: () => void;
  formOpen: boolean;
  empty: boolean;
  emptyText: string;
  emptyAction: string;
  error: string | null;
  children: ReactNode;
}) {
  return (
    <div className="mx-auto max-w-3xl space-y-5 px-4 py-6 sm:px-6">
      <InlineAlert>{error}</InlineAlert>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="min-w-0">
          <h1 className="flex items-center gap-2 text-xl font-bold text-white">
            <Icon className="size-5 text-blue-400" />
            {title}
          </h1>
          <p className="mt-0.5 text-xs text-zinc-400">{subtitle}</p>
        </div>
        {!formOpen && (
          <Button onClick={onAdd} className="bg-blue-600 px-3 py-1.5 text-xs text-white hover:bg-blue-700">
            <Plus className="mr-1 size-3.5" />
            {addLabel}
          </Button>
        )}
      </div>
      {empty && !formOpen ? (
        <div className="py-16 text-center text-zinc-500">
          <Icon className="mx-auto mb-3 size-8 opacity-30" />
          <p className="text-sm">{emptyText}</p>
          <button type="button" onClick={onAdd} className="mt-3 min-h-11 cursor-pointer px-3 text-xs text-blue-400 hover:text-blue-300">
            {emptyAction}
          </button>
        </div>
      ) : (
        <div className="space-y-3">{children}</div>
      )}
    </div>
  );
}

export function FormButtons({ busy, saveLabel, onCancel, cancelLabel }: { busy: boolean; saveLabel: string; onCancel: () => void; cancelLabel: string }) {
  return (
    <div className="flex justify-end gap-2 pt-2">
      <Button type="button" onClick={onCancel} className="bg-zinc-800 px-3 py-1.5 text-xs text-zinc-300 hover:bg-zinc-700">
        {cancelLabel}
      </Button>
      <Button type="submit" disabled={busy} className="bg-blue-600 px-3 py-1.5 text-xs text-white hover:bg-blue-700">
        {saveLabel}
      </Button>
    </div>
  );
}
