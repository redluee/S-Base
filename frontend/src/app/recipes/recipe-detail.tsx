"use client";

import { useState } from "react";
import { useRouter } from "next/navigation";
import { api, apiErrorMessage } from "@/lib/api";
import { t } from "@/lib/lang";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { ButtonLink } from "@/components/ui/button-link";
import { InlineAlert } from "@/components/ui/inline-alert";
import {
  AlertDialogRoot,
  AlertDialogTrigger,
  AlertDialogPopup,
  AlertDialogTitle,
  AlertDialogDescription,
  AlertDialogActions,
  AlertDialogClose,
} from "@/components/ui/alert-dialog";
import { getFlag } from "@/app/recipes/kitchens";
import Link from "next/link";
import { ArrowLeft, CircleDashed } from "lucide-react";
import type { FullRecipe } from "@backend/types/recipes";
import { RatingPicker } from "./rating-picker";
import { RECIPE_STATUSES, STATUS_SELECTED, statusBadge } from "./recipe-status";

const unitLabels: Record<string, string> = {
	g: t("g"),
	kg: "kg",
	ml: "ml",
	l: "l",
	pcs: t("pcs"),
	tsp: t("tsp"),
	tbsp: t("tbsp"),
	pinch: t("pinch"),
};

export function RecipeDetail({ recipe }: { recipe: FullRecipe }) {
	const router = useRouter();
	const [open, setOpen] = useState(false);

	const [error, setError] = useState<string | null>(null);

	async function run(action: () => Promise<unknown>, after: () => void = () => router.refresh()) {
		setError(null);
		try {
			await action();
			after();
		} catch (err) {
			setError(apiErrorMessage(err, "Save failed"));
		}
	}

	const handleDelete = () =>
		run(
			() => api.recipes.delete(recipe.recipeId),
			() => {
				router.push("/recipes");
				router.refresh();
			},
		);
	const handleStatusChange = (status: string) => run(() => api.recipes.updateStatus(recipe.recipeId, status));
	const handleRatingChange = (rating: number | null) => run(() => api.recipes.updateRating(recipe.recipeId, rating));

	return (
		<div>
			<Link
				href="/recipes"
				className="group -mt-3 mb-3 inline-flex min-h-11 items-center gap-1.5 text-sm text-muted-foreground transition-colors hover:text-foreground"
			>
				<ArrowLeft className="size-4 transition-transform duration-150 ease-out group-hover:-translate-x-0.5" />
				{t("Taste tracker")}
			</Link>

			<div className="flex flex-col sm:flex-row sm:items-start justify-between gap-4 mb-6">
				<div>
					<h1 className="font-display text-3xl text-foreground mb-2">
						{recipe.name}
					</h1>
					<div className="flex items-center gap-3 text-sm text-muted-foreground">
						<Badge className={statusBadge(recipe.status)}>
							{t(recipe.status)}
						</Badge>
						{recipe.cookingTime != null && recipe.cookingTime > 0 && (
							<span className="inline-flex items-center gap-1">
								<svg
									className="size-3.5"
									fill="none"
									viewBox="0 0 24 24"
									stroke="currentColor"
									strokeWidth={1.5}
								>
									<path
										strokeLinecap="round"
										strokeLinejoin="round"
										d="M12 6v6h4.5m4.5 0a9 9 0 1 1-18 0 9 9 0 0 1 18 0Z"
									/>
								</svg>
								{recipe.cookingTime} min
							</span>
						)}
						{recipe.kitchen && (
							<span className="inline-flex items-center gap-1">
								<span className="text-lg">{getFlag(recipe.kitchen)}</span>
								{recipe.kitchen}
							</span>
						)}
					</div>
				</div>
				<div className="flex gap-2 shrink-0">
					<ButtonLink
						href={`/recipes/${recipe.recipeId}/edit`}
						variant="outline"
						size="sm"
					>
						{t("Edit")}
					</ButtonLink>
				<AlertDialogRoot open={open} onOpenChange={setOpen}>
					<AlertDialogTrigger
						render={
							<Button
								variant="outline"
								size="sm"
								className="border-destructive text-destructive hover:bg-destructive/10"
							>
								{t("Delete")}
							</Button>
						}
					/>
					<AlertDialogPopup>
						<AlertDialogTitle>{t("Delete this recipe?")}</AlertDialogTitle>
						<AlertDialogDescription>
							{t("This action cannot be undone.")}
						</AlertDialogDescription>
						<AlertDialogActions>
							<AlertDialogClose
								render={
									<Button variant="outline" size="sm">
										{t("Cancel")}
									</Button>
								}
							/>
							<Button
								variant="destructive"
								size="sm"
								onClick={() => {
									setOpen(false);
									handleDelete();
								}}
							>
								{t("Delete")}
							</Button>
						</AlertDialogActions>
					</AlertDialogPopup>
				</AlertDialogRoot>
				</div>
			</div>

			<InlineAlert className="mb-6">{error}</InlineAlert>

			{recipe.description && (
				<p className="text-foreground mb-8 leading-relaxed max-w-prose">
					{recipe.description}
				</p>
			)}

			<section className="mb-8">
				<h2 className="text-sm font-medium text-muted-foreground mb-3">
					{t("Rating")}
				</h2>
				<RatingPicker value={recipe.rating} onChange={handleRatingChange} />
			</section>

			<section className="mb-8">
				<h2 className="text-sm font-medium text-muted-foreground mb-3">
					{t("Status")}
				</h2>
				<div className="flex gap-2 flex-wrap">
					{RECIPE_STATUSES.map(
						(s) => (
							<button
								key={s}
								type="button"
								aria-pressed={recipe.status === s}
								onClick={() => handleStatusChange(s)}
								className={`min-h-11 px-3 py-1.5 sm:min-h-0 rounded-lg text-sm font-medium origin-center transition-[transform,background-color,border-color,color,box-shadow] duration-150 ease-out active:scale-[1.03] ${
									recipe.status === s
										? STATUS_SELECTED[s]
										: "bg-zinc-800/60 border border-zinc-700 text-foreground hover:bg-zinc-700/60 hover:border-zinc-600"
								}`}
							>
								{t(s)}
							</button>
						),
					)}
				</div>
			</section>

			<section className="mb-8">
				{recipe.ingredients?.length > 0 ? (
					<div className="rounded-xl border border-border overflow-hidden">
						<table className="w-full text-sm">
							<thead>
								<tr className="bg-brand/20 border-b border-brand">
									<th className="text-left p-3 text-white font-normal">
										{t("Ingredients")}
									</th>
									<th className="text-right p-3 text-white font-normal">
										{t("Quantity")}
									</th>
									<th className="text-right p-3 text-white font-normal">
										{t("Unit")}
									</th>
								</tr>
							</thead>
							<tbody>
								{recipe.ingredients.map((ing, i: number) => (
									<tr
										key={i}
										className={`border-b border-border/50 last:border-0 transition-colors ${
											ing.isOptional ? "opacity-60 light:opacity-90" : ""
										}`}
									>
										<td className="p-3 text-foreground">
											<span className="inline-flex items-center gap-1.5">
												{ing.name}
												{ing.isOptional && (
													<span title={t("Optional")}>
														<CircleDashed
															className="size-3.5 text-muted-foreground shrink-0 cursor-help"
														/>
													</span>
												)}
											</span>
										</td>
										<td className="p-3 text-right text-foreground">
											{ing.quantity}
										</td>
										<td className="p-3 text-right text-muted-foreground">
											{(ing.unit && unitLabels[ing.unit]) ?? ing.unit}
										</td>
									</tr>
								))}
							</tbody>
						</table>
					</div>
				) : (
					<p className="text-muted-foreground text-sm">
						{t("No ingredients listed.")}
					</p>
				)}
			</section>

			{recipe.steps?.length > 0 && (
				<section className="mb-8">
					<h2 className="text-sm font-medium text-muted-foreground mb-3">
						{t("Steps")}
					</h2>
					<div className="flex flex-col gap-3">
						{recipe.steps.map((step) => (
							<div key={step.stepId} className="flex items-start gap-3">
								<div className="flex items-center justify-center w-8 h-8 rounded-full border-2 border-brand text-brand text-sm font-bold shrink-0">
									{step.stepNumber}
								</div>
								<p className="text-foreground leading-relaxed pt-1">
									{step.description}
								</p>
							</div>
						))}
					</div>
				</section>
			)}
		</div>
	);
}
