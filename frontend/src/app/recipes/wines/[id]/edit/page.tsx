import { notFoundOn404, serverApi } from "@/lib/server-api";

import Link from "next/link";
import { t } from "@/lib/lang";
import { WineForm } from "../../wine-form";
import { pageId } from "@/lib/page-id";
import { dataKey } from "@/lib/data-key";

export default async function EditWinePage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  const wine = await notFoundOn404(serverApi.wines.get(pageId(id)));

  return (
    <div className="max-w-4xl mx-auto px-4 sm:px-6 py-6">
        <div className="flex items-center justify-between mb-6">
          <div>
            <Link
              href="/recipes/wines"
              className="group -mt-3 inline-flex min-h-11 items-center gap-1.5 text-xs font-medium text-muted-foreground transition-colors hover:text-brand sm:text-sm"
            >
              <svg className="size-4 transition-transform group-hover:-translate-x-0.5" fill="none" viewBox="0 0 24 24" stroke="currentColor" strokeWidth={2}>
                <path strokeLinecap="round" strokeLinejoin="round" d="M10.5 19.5 3 12m0 0 7.5-7.5M3 12h18" />
              </svg>
              <span>{t("Wines")}</span>
            </Link>
            <h1 className="font-display text-2xl sm:text-3xl text-foreground flex items-center gap-2">
              <span>🍷</span>
              <span>{t("Edit Wine")}</span>
            </h1>
          </div>
        </div>

        <WineForm key={dataKey(wine)} wine={wine} />
      </div>
  );
}
