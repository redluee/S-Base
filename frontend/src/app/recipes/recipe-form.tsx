"use client";

import { DEFAULT_RECIPE_STATUS, DEFAULT_RECIPE_UNIT } from "@backend/shared/recipes";
import { useState } from "react";
import { useRouter } from "next/navigation";
import { api, apiErrorMessage } from "@/lib/api";
import { t } from "@/lib/lang";
import { Button } from "@/components/ui/button";
import { InlineAlert } from "@/components/ui/inline-alert";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import { KitchenCombobox } from "./kitchen-combobox";
import { RatingPicker } from "./rating-picker";
import { checkRecipeForm, fieldIdOf, isFilledIngredient } from "./recipe-form-check";
import { RecipeIngredientList, type IngredientRow } from "./recipe-ingredient-list";
import { RecipeStepList, type StepRow } from "./recipe-step-list";
import { Loader2 } from "lucide-react";
import type { FullRecipe, RecipeDraft } from "@backend/types/recipes";
import { RECIPE_STATUSES, STATUS_IDLE, STATUS_SELECTED } from "./recipe-status";

export function RecipeForm({
  initial,
  draft,
}: {
  initial?: FullRecipe;
  draft?: RecipeDraft;
}) {
  const router = useRouter();
  const isEdit = !!initial;
  const source = initial ?? draft;

  const [name, setName] = useState(source?.name ?? "");
  const [description, setDescription] = useState(source?.description ?? "");
  const [cookingTime, setCookingTime] = useState(source?.cookingTime?.toString() ?? "");
  const [kitchen, setKitchen] = useState(source?.kitchen ?? "");
  const [status, setStatus] = useState(initial?.status ?? DEFAULT_RECIPE_STATUS);
  const [rating, setRating] = useState(initial?.rating ?? null);
  const [ingredients, setIngredients] = useState<IngredientRow[]>(
    source?.ingredients?.map((i, idx: number) => ({
      id: `ing-${idx}`,
      name: i.name,
      quantity: i.quantity.toString(),
      unit: i.unit ?? DEFAULT_RECIPE_UNIT,
      isOptional: i.isOptional ?? false,
    })) ?? [],
  );
  const [steps, setSteps] = useState<StepRow[]>(
    source?.steps?.map((s, idx: number) => ({
      id: `step-${idx}`,
      description: s.description,
    })) ?? [],
  );
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [errors, setErrors] = useState<Record<string, string>>({});

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError(null);

    const problems = checkRecipeForm({ name, cookingTime, ingredients });
    setErrors(problems);
    const [first] = Object.keys(problems);
    if (first) {
      const field = document.getElementById(fieldIdOf(first));
      field?.focus({ preventScroll: true });
      field?.scrollIntoView({ behavior: "smooth", block: "center" });
      return;
    }
    setLoading(true);

    const data = {
      name,
      description: description.trim() || null,
      cookingTime: cookingTime ? Math.round(Number(cookingTime)) : null,
      kitchen: kitchen.trim() || null,
      status,
      rating,
      ingredients: ingredients
        .filter(isFilledIngredient)
        .map((ing, i) => ({
          name: ing.name.trim(),
          quantity: Number(ing.quantity),
          unit: ing.unit,
          sortOrder: i,
          isOptional: ing.isOptional,
        })),
      steps: steps
        .filter((s) => s.description.trim())
        .map((s) => ({ description: s.description })),
    };

    try {
      let result;
      if (isEdit) {
        result = await api.recipes.update(initial.recipeId, data);
      } else {
        result = await api.recipes.create(data);
      }
      router.push(`/recipes/${result.recipeId}`);
      router.refresh();
    } catch (err) {
      setError(apiErrorMessage(err, "Failed to save recipe. Please try again."));
      setLoading(false);
    }
  }

  return (
    <>
      <style>{`
        @keyframes ingredient-enter {
          from { opacity: 0; transform: translateY(-8px) scale(0.97); }
          to { opacity: 1; transform: translateY(0) scale(1); }
        }
        @keyframes ingredient-exit {
          to { opacity: 0; transform: translateY(-8px) scale(0.97); }
        }
        .ingredient-enter {
          animation: ingredient-enter 250ms cubic-bezier(0.23, 1, 0.32, 1) both;
        }
        .ingredient-exit {
          animation: ingredient-exit 200ms cubic-bezier(0.23, 1, 0.32, 1) both;
          pointer-events: none;
        }
        @media (prefers-reduced-motion: reduce) {
          .ingredient-enter,
          .ingredient-exit { animation: none; }
        }
      `}</style>

      <form onSubmit={handleSubmit} noValidate className="flex flex-col gap-6 sm:gap-8">
        <div className="bg-card ring-1 ring-foreground/10 rounded-xl p-4 sm:p-6">
          <h2 className="text-sm font-medium text-muted-foreground mb-4">{t("Basic Info")}</h2>
          <div className="flex flex-col gap-4">
            <div className="grid gap-1.5 sm:gap-2">
              <Label htmlFor="name">{t("Name")}</Label>
              <Input
                id="name"
                value={name}
                onChange={(e) => {
                  setName(e.target.value);
                  if (errors.name) {
                    setErrors((prev) => {
                      const next = { ...prev };
                      delete next.name;
                      return next;
                    });
                  }
                }}
                required
                placeholder={t("e.g. Grilled Chicken with Salsa")}
                className={`bg-white/5 h-9 sm:h-8 transition-all duration-150 focus-visible:border-brand/50 ${
                  errors.name ? "border-red-500/50 focus-visible:ring-red-500/30" : "border-border"
                }`}
              />
              {errors.name && (
                <span className="text-xs text-red-400 mt-0.5">
                  {errors.name}
                </span>
              )}
            </div>
            <div className="grid gap-1.5 sm:gap-2">
              <Label htmlFor="description">{t("Description")}</Label>
              <Textarea
                id="description"
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                placeholder={t("A brief description of the dish...")}
                className="bg-white/5 border-border min-h-[80px] transition-all duration-150 focus-visible:border-brand/50"
              />
            </div>
          </div>
        </div>

        <div className="bg-card ring-1 ring-foreground/10 rounded-xl p-4 sm:p-6">
          <h2 className="text-sm font-medium text-muted-foreground mb-4">{t("Details")}</h2>
          <div className="flex flex-col gap-4">
            <div className="grid grid-cols-2 gap-3 sm:gap-4">
              <div className="grid gap-1.5 sm:gap-2">
                <Label htmlFor="cookingTime">{t("Cooking time (min)")}</Label>
                <Input
                  id="cookingTime"
                  type="number"
                  min="0"
                  value={cookingTime}
                  onChange={(e) => {
                    if (!e.target.value.startsWith("-")) {
                      setCookingTime(e.target.value);
                    }
                    if (errors.cookingTime) {
                      setErrors((prev) => {
                        const next = { ...prev };
                        delete next.cookingTime;
                        return next;
                      });
                    }
                  }}
                  placeholder="30"
                  className={`bg-white/5 h-9 sm:h-8 transition-all duration-150 focus-visible:border-brand/50 ${
                    errors.cookingTime ? "border-red-500/50 focus-visible:ring-red-500/30" : "border-border"
                  }`}
                />
                {errors.cookingTime && (
                  <span className="text-xs text-red-400 mt-0.5">
                    {errors.cookingTime}
                  </span>
                )}
              </div>
              <div className="grid gap-1.5 sm:gap-2">
                <Label htmlFor="kitchen">{t("Kitchen")}</Label>
                <KitchenCombobox value={kitchen} onChange={setKitchen} />
              </div>
            </div>

            <div className="grid gap-1.5 sm:gap-2">
              <Label>{t("Status")}</Label>
              <div className="flex gap-1.5 flex-wrap">
                {RECIPE_STATUSES.map((s) => (
                  <button
                    key={s}
                    type="button"
                    aria-pressed={status === s}
                    onClick={() => setStatus(s)}
                    className={`max-sm:min-h-11 px-3 py-1.5 rounded-lg text-xs sm:text-sm font-medium transition-all active:scale-[0.97] ${
                      status === s ? STATUS_SELECTED[s] : STATUS_IDLE
                    }`}
                  >
                    {t(s)}
                  </button>
                ))}
              </div>
            </div>

            <div className="grid gap-1.5 sm:gap-2">
              <Label>{t("Rating")}</Label>
              <RatingPicker value={rating} onChange={setRating} />
            </div>
          </div>
        </div>

        <RecipeIngredientList
          ingredients={ingredients}
          onChange={setIngredients}
          errors={errors}
          setErrors={setErrors}
        />

        <RecipeStepList
          steps={steps}
          onChange={setSteps}
        />

        <InlineAlert>{error}</InlineAlert>

        <Button
          type="submit"
          disabled={loading}
          className="bg-brand text-zinc-900 hover:bg-brand-hover h-10 sm:h-10 transition-all active:scale-[0.97] disabled:active:scale-100 text-sm sm:text-base"
        >
          {loading ? (
            <span className="flex items-center gap-2">
              <Loader2 className="size-4 animate-spin" />
              {t("Saving...")}
            </span>
          ) : isEdit ? (
            t("Save Changes")
          ) : (
            t("Create Recipe")
          )}
        </Button>
      </form>
    </>
  );
}
