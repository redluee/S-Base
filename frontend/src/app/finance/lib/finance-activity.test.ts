import { describe, expect, it } from "bun:test";
import type { FinanceTransaction } from "@backend/types/finance";
import {
  activityAmount,
  activityKind,
  activityTotals,
  buildActivity,
  visibleActivity,
} from "./finance-activity";

let nextId = 1;
function tx(date: string, amountCents: number, name: string, extra: Partial<FinanceTransaction> = {}): FinanceTransaction {
  return {
    id: nextId++,
    accountId: 1,
    date,
    amountCents,
    name,
    description: "",
    internalTransfer: false,
    automaticTransfer: false,
    ...extra,
  };
}

const salary = tx("2026-12-01", 250000, "Employer");
const shop = tx("2026-12-02", -4500, "Shop", { accountId: 2 });
const shopAgain = tx("2026-12-02", -1500, " shop ");
const transfer = tx("2026-12-03", -90000, "Savings", { internalTransfer: true, counterpartyAccountId: 2 });
const entries = [shop, transfer, salary, shopAgain];

describe("Activity list", () => {
  it("classifies internal transfers apart from income and spending", () => {
    expect([salary, shop, transfer].map(activityKind)).toEqual(["in", "out", "transfer"]);
    expect(activityAmount(transfer)).toBe(activityAmount(tx("2026-12-03", 90000, "x", { internalTransfer: true })));
    expect(activityAmount(shop).startsWith("−")).toBe(true);
  });

  it("formats row amounts in exact cents", () => {
    const plain = (value: string) => value.replace(/\s/g, " ");
    expect(plain(activityAmount(salary))).toBe("+€ 2.500,00");
    expect(plain(activityAmount(tx("2026-12-02", -1234, "x")))).toBe("−€ 12,34");
    expect(plain(activityAmount(transfer))).toBe("€ 900,00");
  });

  it("uses the backend activity unfiltered and the loaded list when filtered", () => {
    const backend = { incomeCents: 1, spendingCents: 2, netCents: -1, transactionCount: 3, excludedCount: 0, coverage: [], accounts: [] };
    const out = buildActivity(entries, { type: "out", sort: "newest", group: "none" });
    expect(activityTotals("all", backend, null)).toEqual({ count: 3, inCents: 1, outCents: 2 });
    expect(activityTotals("out", backend, out)).toEqual({ count: 2, inCents: 0, outCents: 6000 });
    expect(activityTotals("all", undefined, out)).toEqual({ count: 2, inCents: 0, outCents: 6000 });
    expect(activityTotals("in", backend, null)).toBeNull();
  });

  it("totals in and out over the filtered list, excluding transfers", () => {
    const all = buildActivity(entries, { type: "all", sort: "newest", group: "none" });
    expect(all.list).toHaveLength(4);
    expect(all).toMatchObject({ inCents: 250000, outCents: 6000 });
    const out = buildActivity(entries, { type: "out", sort: "newest", group: "none" });
    expect(out.list.map((entry) => entry.id)).toEqual([shopAgain.id, shop.id]);
    expect(out).toMatchObject({ inCents: 0, outCents: 6000 });
    expect(buildActivity(entries, { type: "transfer", sort: "newest", group: "none" }).list).toEqual([transfer]);
  });

  it("sorts by date or absolute amount", () => {
    const ids = (sort: "newest" | "oldest" | "largest" | "smallest") =>
      buildActivity(entries, { type: "all", sort, group: "none" }).list.map((entry) => entry.id);
    expect(ids("newest")).toEqual([transfer.id, shopAgain.id, shop.id, salary.id]);
    expect(ids("oldest")).toEqual([salary.id, shop.id, shopAgain.id, transfer.id]);
    expect(ids("largest")).toEqual([salary.id, transfer.id, shop.id, shopAgain.id]);
    expect(ids("smallest")).toEqual([shopAgain.id, shop.id, transfer.id, salary.id]);
  });

  it("groups by day in date order and other groupings by volume", () => {
    const days = buildActivity(entries, { type: "all", sort: "oldest", group: "day" }).groups;
    expect(days.map((group) => group.key)).toEqual(["2026-12-01", "2026-12-02", "2026-12-03"]);
    expect(days[1]).toMatchObject({ netCents: -6000, movedCents: 0 });
    expect(days[2]).toMatchObject({ netCents: 0, movedCents: 90000 });
    const sources = buildActivity(entries, { type: "all", sort: "newest", group: "source" }).groups;
    expect(sources.map((group) => group.key)).toEqual(["employer", "savings", "shop"]);
    expect(sources[2].rows).toHaveLength(2);
    const accounts = buildActivity(entries, { type: "all", sort: "newest", group: "account" }).groups;
    expect(accounts.map((group) => group.key)).toEqual(["1", "2"]);
    const kinds = buildActivity(entries, { type: "all", sort: "newest", group: "type" }).groups;
    expect(kinds.map((group) => group.key)).toEqual(["in", "transfer", "out"]);
  });

  it("limits visible rows across groups", () => {
    const { groups } = buildActivity(entries, { type: "all", sort: "newest", group: "day" });
    const { visible, shown } = visibleActivity(groups, 2);
    expect(shown).toBe(2);
    expect(visible.map((part) => [part.group.key, part.rows.length, part.offset])).toEqual([
      ["2026-12-03", 1, 0],
      ["2026-12-02", 1, 1],
    ]);
    expect(visibleActivity(groups, 30).shown).toBe(4);
  });
});
