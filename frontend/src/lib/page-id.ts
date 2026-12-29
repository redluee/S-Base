import { notFound } from "next/navigation";

/** The record id from a page URL; anything that is not a whole positive number shows the not-found page. */
export function pageId(value: string): number {
  if (!/^\d{1,15}$/.test(value) || Number(value) === 0) notFound();
  return Number(value);
}
