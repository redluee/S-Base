import { LoaderCircle } from "lucide-react";
import type { ReactNode } from "react";
import { t } from "@/lib/lang";
import { ActionButton } from "./icon-button";

export function Loading() {
  return (
    <div role="status" className="flex justify-center py-10 text-zinc-400">
      <LoaderCircle className="size-6 animate-spin motion-reduce:animate-none" />
      <span className="sr-only">{t("photos.loading")}</span>
    </div>
  );
}

export function LoadError({ message, onRetry }: { message: string; onRetry: () => void }) {
  return (
    <div role="alert" className="flex flex-col items-start gap-3 py-6">
      <p className="text-sm text-destructive">{message}</p>
      <ActionButton tone="outline" onClick={onRetry}>
        {t("photos.retry")}
      </ActionButton>
    </div>
  );
}

export function EmptyState({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <div className="max-w-[46ch] py-10">
      <h2 className="mb-2 text-lg font-semibold text-white">{title}</h2>
      <div className="text-sm text-zinc-400">{children}</div>
    </div>
  );
}

export function PageTitle({ children }: { children: ReactNode }) {
  return <h1 className="mt-3 mb-5 font-display text-3xl leading-tight text-balance text-white md:text-5xl">{children}</h1>;
}
