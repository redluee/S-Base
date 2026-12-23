import { t } from "@/lib/lang";

export function EmptyNote({ text = t("lists.view.empty") }: { text?: string }) {
  return <p className="px-6 py-10 text-center text-sm text-balance text-muted-foreground">{text}</p>;
}
