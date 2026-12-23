import { describe, expect, it } from "bun:test";
import { readdirSync, readFileSync, statSync } from "node:fs";
import { join } from "node:path";
import { listsNl } from "@/lib/lists-lang";
import { listsChecklistNl } from "@/lib/lists-checklist-lang";
import { listsCollectionNl } from "@/lib/lists-collection-lang";
import { listsWishlistNl } from "@/lib/lists-wishlist-lang";
import { t } from "@/lib/lang";

function sources(dir: string): string[] {
  return readdirSync(dir).flatMap((name) => {
    const path = join(dir, name);
    if (statSync(path).isDirectory()) return sources(path);
    return /\.tsx?$/.test(name) && !name.includes(".test.") ? [path] : [];
  });
}

const known = { ...listsNl, ...listsWishlistNl, ...listsChecklistNl, ...listsCollectionNl };
const KINDS = ["wishlist", "checklist", "collection"];

describe("lists strings", () => {
  it("defines every literal lists.* key used under app/lists", () => {
    const missing = new Set<string>();
    for (const file of sources(join(import.meta.dir))) {
      const code = readFileSync(file, "utf8");
      for (const match of code.matchAll(/\bt\(\s*["'`](lists\.[A-Za-z0-9_.]+)["'`]/g)) {
        if (!(match[1] in known)) missing.add(`${match[1]} (${file.split("app/")[1]})`);
      }
    }
    expect([...missing]).toEqual([]);
  });

  it("defines the per-kind families used by the shared parts", () => {
    for (const kind of KINDS) {
      for (const family of ["lists.add", "lists.add.placeholder", "lists.groups.title", "lists.groups.hint", "lists.groups.placeholder", "lists.groups.empty", "lists.sheet.namePlaceholder"]) {
        expect(known[`${family}.${kind}`]).toBeDefined();
      }
      expect(known[`lists.kind.${kind}`]).toBeDefined();
      expect(known[`lists.kind.${kind}.hint`]).toBeDefined();
    }
    for (const style of ["plain", "quotes", "stages", "links"]) {
      expect(known[`lists.style.${style}`]).toBeDefined();
      expect(known[`lists.style.${style}.hint`]).toBeDefined();
    }
    for (const status of ["open", "busy", "done"]) expect(known[`lists.status.${status}`]).toBeDefined();
    for (const key of ["always", "daily", "mon", "tue", "wed", "thu", "fri", "sat", "sun"]) expect(known[`lists.schedule.${key}`]).toBeDefined();
    for (const kind of ["list", "group", "item", "option"]) expect(known[`lists.search.kind.${kind}`]).toBeDefined();
  });

  it("translates placeholders", () => {
    expect(t("lists.add.added", { count: "3" })).toBe("3 toegevoegd");
  });
});
