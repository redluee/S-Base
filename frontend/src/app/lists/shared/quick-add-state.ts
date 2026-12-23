import { LIST_ITEM_TITLE_MAX, normalizeLine } from "@backend/shared/lists";
import type { ListItem, SList } from "@backend/types/lists";
import type { ItemInput } from "../store-types";
import { parseQuoteInput, parseWishInput, splitLines } from "./parsers";

export type LineParser = (line: string) => ItemInput;

export function defaultParser(list: Pick<SList, "kind" | "style">): LineParser {
  if (list.kind === "wishlist") return (line) => parseWishInput(line);
  if (list.kind === "collection" && list.style === "quotes") return (line) => parseQuoteInput(line);
  if (list.kind === "collection" && list.style === "links") {
    return (line) => {
      const { title, url } = parseWishInput(line);
      return { title, url };
    };
  }
  return (line) => ({ title: normalizeLine(line).slice(0, LIST_ITEM_TITLE_MAX) });
}

export function parseLines(lines: string[], parse: LineParser): ItemInput[] {
  return lines.flatMap((line) => {
    const input = parse(line);
    return input.title.trim() ? [input] : [];
  });
}

export function pastedLines(text: string): string[] | null {
  const lines = splitLines(text);
  return lines.length > 1 ? lines : null;
}

export function needsPreview(list: Pick<SList, "kind" | "style">, item: Pick<ListItem, "url" | "title" | "priceCents">): boolean {
  if (!item.url) return false;
  if (item.title === item.url) return true;
  return list.kind === "wishlist" && item.priceCents === null;
}
