import {
  LIST_AUTHOR_MAX,
  LIST_ITEM_TITLE_MAX,
  LIST_NAME_MAX,
  LIST_NOTE_MAX,
  LIST_PAGE_MAX,
  LIST_PRICE_MAX_CENTS,
  normalizeLine,
  normalizeUrl,
} from "../../shared/lists";
import { ValidationError } from "../../utils/errors";

export function cleanName(value: string): string {
  const name = normalizeLine(value);
  if (name.length === 0) throw new ValidationError("lists.nameRequired");
  if (name.length > LIST_NAME_MAX) throw new ValidationError("lists.nameTooLong", { max: LIST_NAME_MAX });
  return name;
}

export function cleanTitle(value: string): string {
  const title = normalizeLine(value);
  if (title.length === 0) throw new ValidationError("lists.titleRequired");
  if (title.length > LIST_ITEM_TITLE_MAX) throw new ValidationError("lists.titleTooLong", { max: LIST_ITEM_TITLE_MAX });
  return title;
}

export function cleanNote(value: string): string {
  if (value.length > LIST_NOTE_MAX) throw new ValidationError("lists.noteTooLong", { max: LIST_NOTE_MAX });
  return value;
}

export function cleanAuthor(value: string | null): string | null {
  if (value === null) return null;
  const author = normalizeLine(value);
  if (author.length > LIST_AUTHOR_MAX) throw new ValidationError("lists.authorTooLong", { max: LIST_AUTHOR_MAX });
  return author.length > 0 ? author : null;
}

export function cleanUrl(value: string | null): string | null {
  if (value === null || value.trim().length === 0) return null;
  const url = normalizeUrl(value);
  if (!url) throw new ValidationError("lists.invalidUrl");
  return url;
}

export function cleanPrice(value: number | null): number | null {
  if (value === null) return null;
  if (!Number.isInteger(value) || value < 0 || value > LIST_PRICE_MAX_CENTS) {
    throw new ValidationError("lists.invalidPrice");
  }
  return value;
}

export function checkPriceRange(priceCents: number | null, priceMaxCents: number | null): void {
  if (priceMaxCents !== null && (priceCents === null || priceMaxCents < priceCents)) {
    throw new ValidationError("lists.invalidPrice");
  }
}

export function cleanPage(value: number | null): number | null {
  if (value === null) return null;
  if (!Number.isInteger(value) || value < 1 || value > LIST_PAGE_MAX) {
    throw new ValidationError("lists.invalidPage", { max: LIST_PAGE_MAX });
  }
  return value;
}

export function cleanPosition(value: number): number {
  if (!Number.isFinite(value)) throw new ValidationError("lists.invalidPosition");
  return value;
}

export function nowIso(): string {
  return new Date().toISOString();
}
