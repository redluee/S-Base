import type { OptionVerdict } from "@backend/shared/lists";
import type { ListOption } from "@backend/types/lists";

const RANK: Record<OptionVerdict, number> = { chosen: 0, open: 1, rejected: 2 };

export function orderOptions(options: ListOption[]): ListOption[] {
  return options
    .map((option, index) => ({ option, index }))
    .sort((a, b) => RANK[a.option.verdict] - RANK[b.option.verdict] || a.index - b.index)
    .map(({ option }) => option);
}

export type OptionLook = "chosen" | "dimmed" | "rejected" | "plain";

export function optionLook(option: Pick<ListOption, "verdict">, options: Pick<ListOption, "verdict">[]): OptionLook {
  if (option.verdict === "chosen") return "chosen";
  if (option.verdict === "rejected") return "rejected";
  return options.some((other) => other.verdict === "chosen") ? "dimmed" : "plain";
}

export function chosenOption(options: ListOption[]): ListOption | undefined {
  return options.find((option) => option.verdict === "chosen");
}
