import { notFoundOn404, serverApi } from "@/lib/server-api";

import { RecipeForm } from "../../recipe-form";
import Link from "next/link";
import { ArrowLeft } from "lucide-react";
import { t } from "@/lib/lang";
import { pageId } from "@/lib/page-id";
import { dataKey } from "@/lib/data-key";

export default async function EditRecipePage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  const recipe = await notFoundOn404(serverApi.recipes.get(pageId(id)));

  return (
    <div className="max-w-4xl mx-auto px-4 sm:px-6 py-6 animate-in fade-in slide-in-from-top-2 duration-300 [transition-timing-function:cubic-bezier(0.23,1,0.32,1)]">
        <Link
          href={`/recipes/${id}`}
          className="group -mt-3 mb-3 inline-flex min-h-11 items-center gap-1.5 text-sm text-muted-foreground transition-colors hover:text-foreground"
        >
          <ArrowLeft className="size-4 transition-transform duration-150 ease-out group-hover:-translate-x-0.5" />
          {t("Back to recipe")}
        </Link>
        <h1 className="font-display text-2xl sm:text-3xl text-foreground mb-6 sm:mb-8">
          {t("Edit Recipe")}
        </h1>
        <RecipeForm key={dataKey(recipe)} initial={recipe} />
      </div>
  );
}
