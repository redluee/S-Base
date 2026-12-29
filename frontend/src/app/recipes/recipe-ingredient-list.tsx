"use client";

import { useEffect, useState, type Dispatch, type SetStateAction } from "react";
import { GripVertical, X, ChevronUp, ChevronDown, CircleDashed, Plus } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { IngredientAutocomplete } from "./ingredient-autocomplete";
import { useRowReorder } from "./use-row-reorder";
import { t } from "@/lib/lang";
import { DEFAULT_RECIPE_UNIT, RECIPE_UNITS } from "@backend/shared/recipes";

export interface IngredientRow {
  id: string;
  name: string;
  quantity: string;
  unit: string;
  isOptional: boolean;
}

interface RecipeIngredientListProps {
  ingredients: IngredientRow[];
  onChange: Dispatch<SetStateAction<IngredientRow[]>>;
  errors: Record<string, string>;
  setErrors: Dispatch<SetStateAction<Record<string, string>>>;
}

export function RecipeIngredientList({
  ingredients,
  onChange,
  errors,
  setErrors,
}: RecipeIngredientListProps) {
  const [animateFirstRender, setAnimateFirstRender] = useState(true);
  const [newAddedIds, setNewAddedIds] = useState<Set<string>>(new Set());
  const [exitingIds, setExitingIds] = useState<Set<string>>(new Set());

  const { container, dragIndex, move, handle, dropZone } = useRowReorder(ingredients, onChange);

  useEffect(() => {
    const timer = setTimeout(() => setAnimateFirstRender(false), 2000);
    return () => clearTimeout(timer);
  }, []);

  function clearErrors(...keys: string[]) {
    setErrors((prev) => Object.fromEntries(Object.entries(prev).filter(([key]) => !keys.includes(key))));
  }

  function addIngredient() {
    const id = `ing-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`;
    setNewAddedIds((prev) => new Set(prev).add(id));
    setTimeout(() => {
      setNewAddedIds((prev) => {
        const next = new Set(prev);
        next.delete(id);
        return next;
      });
    }, 300);
    onChange((rows) => [...rows, { id, name: "", quantity: "1", unit: DEFAULT_RECIPE_UNIT, isOptional: false }]);
    requestAnimationFrame(() => {
      requestAnimationFrame(() => {
        document.getElementById(`ing-name-${id}`)?.focus();
      });
    });
  }

  function removeIngredient(id: string) {
    setExitingIds((prev) => new Set(prev).add(id));
    setTimeout(() => {
      onChange((rows) => rows.filter((row) => row.id !== id));
      clearErrors(`${id}-name`, `${id}-quantity`);
      setExitingIds((prev) => {
        const next = new Set(prev);
        next.delete(id);
        return next;
      });
    }, 200);
  }

  function updateIngredient(id: string, field: keyof Omit<IngredientRow, "id">, value: string | boolean) {
    onChange((rows) => rows.map((row) => (row.id === id ? { ...row, [field]: value } : row)));
  }

  return (
    <div className="bg-card ring-1 ring-foreground/10 rounded-xl p-4 sm:p-6">
      <h2 className="text-sm font-medium text-muted-foreground mb-4">{t("Ingredients")}</h2>

      <div ref={container} {...dropZone} className="flex flex-col gap-2">
        {ingredients.length === 0 && (
          <p className="text-sm text-muted-foreground py-6 sm:py-8 text-center">
            {t("No ingredients yet.")}
          </p>
        )}
        {ingredients.map((ing, i) => (
          <div
            key={ing.id}
            className={`${animateFirstRender || newAddedIds.has(ing.id) ? "ingredient-enter" : ""} flex flex-wrap sm:flex-nowrap items-center gap-1.5 sm:gap-2 rounded-lg border border-border/50 bg-white/[0.02] p-2 sm:p-2.5 transition-colors hover:border-border/80 ${
              exitingIds.has(ing.id) ? "ingredient-exit" : ""
            } ${dragIndex === i ? "opacity-50" : ""}`}
            style={{ animationDelay: exitingIds.has(ing.id) ? "0ms" : `${i * 30}ms` }}
          >
            <div
              {...handle(i)}
              aria-label={t("recipes.moveRow", { name: ing.name || t("Ingredient") })}
              className="hidden cursor-grab items-center justify-center rounded focus-visible:outline-2 focus-visible:outline-brand active:cursor-grabbing sm:flex"
            >
              <GripVertical className="size-4 text-muted-foreground/60 pointer-events-none" aria-hidden="true" />
            </div>
            <div className="w-full sm:flex-1 sm:min-w-0 flex items-center gap-2">
              <div className="flex-1">
                <IngredientAutocomplete
                  id={`ing-name-${ing.id}`}
                  value={ing.name}
                  placeholder={t("Ingredient")}
                  onChange={(value) => {
                    updateIngredient(ing.id, "name", value);
                    clearErrors(`${ing.id}-name`);
                  }}
                  className={errors[`${ing.id}-name`] ? "border-red-500/50 focus-visible:ring-red-500/30" : ""}
                />
                {errors[`${ing.id}-name`] && (
                  <span className="text-xs text-red-400 mt-0.5 block">
                    {errors[`${ing.id}-name`]}
                  </span>
                )}
              </div>
              <Button
                type="button"
                variant="ghost"
                size="icon"
                onClick={() => updateIngredient(ing.id, "isOptional", !ing.isOptional)}
                className={`h-9 sm:h-8 w-9 sm:w-8 transition-all duration-200 rounded-md border shrink-0 ${
                  ing.isOptional
                    ? "border-brand text-brand bg-brand/10 hover:bg-brand/20 shadow-glow-sm"
                    : "border-border/60 text-muted-foreground hover:text-foreground hover:bg-white/5"
                }`}
                title={t("Optional")}
                aria-label={t("Optional")}
                aria-pressed={ing.isOptional}
              >
                <CircleDashed className="size-4" />
              </Button>
              <Button
                type="button"
                variant="ghost"
                size="icon"
                onClick={() => removeIngredient(ing.id)}
                className="sm:hidden h-8 w-8 text-muted-foreground hover:text-red-400 hover:bg-red-950/50 transition-all active:scale-[0.92] shrink-0"
                aria-label={t("recipes.removeRow", { name: ing.name || t("Ingredient") })}
              >
                <X className="size-3.5" />
              </Button>
            </div>
            <div className="flex-1 sm:w-24 sm:flex-none">
              <Input
                id={`ing-qty-${ing.id}`}
                type="number"
                step="any"
                min="0.01"
                value={ing.quantity}
                onChange={(e) => {
                  if (!e.target.value.startsWith("-")) {
                    updateIngredient(ing.id, "quantity", e.target.value);
                  }
                  clearErrors(`${ing.id}-quantity`);
                }}
                placeholder={t("Qty")}
                aria-label={t("Quantity")}
                className={`bg-white/5 h-9 sm:h-8 transition-all focus-visible:border-brand/50 appearance-none ${
                  errors[`${ing.id}-quantity`] ? "border-red-500/50 focus-visible:ring-red-500/30" : "border-border"
                }`}
              />
              {errors[`${ing.id}-quantity`] && (
                <span className="text-xs text-red-400 mt-0.5 block">
                  {errors[`${ing.id}-quantity`]}
                </span>
              )}
            </div>
            <div className="flex-[2] sm:w-28 sm:flex-none">
              <Select value={ing.unit} onValueChange={(v) => updateIngredient(ing.id, "unit", v ?? DEFAULT_RECIPE_UNIT)}>
                <SelectTrigger aria-label={t("Unit")} className="bg-white/5 border-border h-9 sm:h-8 w-full">
                  <SelectValue>{t(ing.unit)}</SelectValue>
                </SelectTrigger>
                <SelectContent>
                  {RECIPE_UNITS.map((u) => (
                    <SelectItem key={u} value={u}>{t(u)}</SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>

            <div className="flex-none flex items-center justify-center gap-1">
              <div className="flex sm:hidden gap-1.5">
                <button
                  type="button"
                  aria-label={t("recipes.moveUp", { name: ing.name || t("Ingredient") })}
                  onClick={() => move(i, i - 1)}
                  disabled={i === 0}
                  className="max-sm:size-11 h-9 w-9 flex items-center justify-center rounded text-muted-foreground/60 hover:text-foreground disabled:opacity-20 disabled:pointer-events-none transition-colors"
                >
                  <ChevronUp className="size-4" />
                </button>
                <button
                  type="button"
                  aria-label={t("recipes.moveDown", { name: ing.name || t("Ingredient") })}
                  onClick={() => move(i, i + 1)}
                  disabled={i === ingredients.length - 1}
                  className="max-sm:size-11 h-9 w-9 flex items-center justify-center rounded text-muted-foreground/60 hover:text-foreground disabled:opacity-20 disabled:pointer-events-none transition-colors"
                >
                  <ChevronDown className="size-4" />
                </button>
              </div>
              <Button
                type="button"
                variant="ghost"
                size="icon"
                onClick={() => removeIngredient(ing.id)}
                className="hidden sm:flex text-muted-foreground hover:text-red-400 hover:bg-red-950/50 transition-all active:scale-[0.92]"
                aria-label={t("recipes.removeRow", { name: ing.name || t("Ingredient") })}
              >
                <X className="size-3.5" />
              </Button>
            </div>
          </div>
        ))}
      </div>

      <Button
        type="button"
        variant="outline"
        onClick={addIngredient}
        className="w-full mt-3 border-border transition-all active:scale-[0.97] text-xs sm:text-sm h-9 sm:h-8"
      >
        <Plus className="size-3.5" />
        {t("Add ingredient")}
      </Button>
    </div>
  );
}
