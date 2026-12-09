import { describe, expect, it } from "bun:test";
import { dashboard } from "@backend/modules/finance/calculations";
import { inferredBalances } from "@backend/modules/finance/inferred-balances";
import type {
  FinanceAccount,
  FinanceObservation,
  FinanceTransaction,
} from "@backend/types/finance";
import { financeHistoryPoints, historyTransactionsByDate } from "./finance-history";

const entry = (id: number, accountId = 1, date = "2025-01-01"): FinanceTransaction => ({
  id, accountId, date, amountCents: -100, name: "Sample transaction", description: "", internalTransfer: false, automaticTransfer: false,
});

describe("Scrub card transactions", () => {
  it("matches dates and selected accounts while retaining same-day names and transfers", () => {
    const entries = [entry(1), { ...entry(2, 2), internalTransfer: true }, entry(3, 3), entry(4, 2, "2025-01-02")];
    const grouped = historyTransactionsByDate(entries, [1, 2]);
    expect(grouped.get("2025-01-01")?.map((value) => value.id)).toEqual([1, 2]);
    expect(grouped.get("2025-01-02")?.map((value) => value.id)).toEqual([4]);
    expect(historyTransactionsByDate(entries, [2]).get("2025-01-01")?.map((value) => value.id)).toEqual([2]);
    expect(historyTransactionsByDate(entries, []).size).toBe(0);
  });
});

const accounts: FinanceAccount[] = [
  {
    id: 1,
    name: "Sample current",
    bank: null,
    type: "current",
    openingDate: "2025-01-01",
    archived: false,
  },
  {
    id: 2,
    name: "Sample savings A",
    bank: null,
    type: "savings",
    openingDate: "2025-01-01",
    archived: false,
  },
  {
    id: 3,
    name: "Sample savings B",
    bank: null,
    type: "savings",
    openingDate: "2025-01-01",
    archived: true,
  },
];
const observations: FinanceObservation[] = [
  { id: 1, accountId: 1, date: "2025-01-01", balanceCents: 10029 },
  { id: 2, accountId: 2, date: "2025-01-01", balanceCents: 50000 },
  { id: 3, accountId: 3, date: "2025-01-01", balanceCents: 20000 },
  { id: 4, accountId: 1, date: "2025-02-01", balanceCents: 5029 },
  { id: 5, accountId: 2, date: "2025-02-01", balanceCents: 55000 },
];
const report = () => dashboard(accounts, observations, "all", "2025-03-01");

describe("Combined money and savings chart", () => {
  it("includes a missing savings account before its closing payout without a peak in any period", () => {
    const balances = inferredBalances({
      accounts: [accounts[0]],
      observations: [
        { id: 1, accountId: 1, date: "2025-01-01", balanceCents: 10000 },
        { id: 2, accountId: 1, date: "2025-02-01", balanceCents: 14000 },
      ],
      monthlyBudgetCents: null, today: "2025-03-01",
    }, [{ accountId: 1, counterpartyIdentity: "sample-closed-savings", savings: true, date: "2025-02-01", amountCents: 4000 }]);
    for (const [period, end] of [["all", "2025-03-01"], ["year", "2025-03-01"], ["month", "2025-01-31"], ["month", "2025-02-28"]] as const) {
      const history = dashboard(balances.accounts, balances.observations, period, end).history;
      expect(financeHistoryPoints(history, "total").every((point) => point.value === 14000)).toBe(true);
      expect(financeHistoryPoints(history, "savings").every((point) => point.value === (point.date < "2025-02-01" ? 4000 : 0))).toBe(true);
    }
  });
  it("uses recorded balances even when an older response includes transfer adjustments", () => {
    const current = accounts[0];
    const report = dashboard([current], [
      { id: 1, accountId: current.id, date: "2025-01-01", balanceCents: 10000 },
      { id: 2, accountId: current.id, date: "2025-01-02", balanceCents: 12000 },
      { id: 3, accountId: current.id, date: "2025-01-03", balanceCents: 11500 },
    ], "all", "2025-01-03");
    const history = report.history.map((point) => ({ ...point, transferAdjustedTotalCents: 99999 }));
    expect(financeHistoryPoints(history, "total").map((point) => point.value)).toEqual([10000, 12000, 11500]);
    expect(financeHistoryPoints(history, String(current.id)).map((point) => point.value)).toEqual([10000, 12000, 11500]);
    const incomplete = history.map((point) => ({ ...point, complete: false }));
    expect(financeHistoryPoints(incomplete, "total").every((point) => point.value === null)).toBe(true);
  });
  it("includes every current and savings balance exactly once, including archived savings", () => {
    const points = financeHistoryPoints(report().history, "total");
    expect(points[0].value).toBe(80029);
    expect(points[0].savingsValue).toBe(70000);
    expect(points.at(-1)?.value).toBe(80029);
    expect(points.at(-1)?.savingsValue).toBe(75000);
    expect(points[0].known).toBe(3);
    expect(points[0].expected).toBe(3);
  });
  it("shows a transfer as stable total money and a changed savings component", () => {
    const points = financeHistoryPoints(report().history, "total");
    const transferred = points.find((point) => point.date === "2025-02-01")!;
    expect(transferred.value! - points[0].value!).toBe(0);
    expect(transferred.savingsValue! - points[0].savingsValue!).toBe(5000);
  });
  it("keeps unknown coverage as gaps without future backfill, while exposing known savings separately", () => {
    const partial = dashboard(
      accounts,
      observations.filter(
        (observation) =>
          observation.accountId !== 1 || observation.date !== "2025-01-01",
      ),
      "all",
      "2025-03-01",
    );
    const points = financeHistoryPoints(partial.history, "total");
    expect(points[0].value).toBeNull();
    expect(points[0].savingsValue).toBe(70000);
    expect(points[0].known).toBe(2);
    expect(points.find((point) => point.date === "2025-02-01")?.value).toBe(80029);
    const unknownSavings = dashboard(
      accounts,
      observations.filter((observation) => observation.accountId !== 3),
      "all",
      "2025-03-01",
    );
    expect(
      financeHistoryPoints(unknownSavings.history, "total").every(
        (point) => point.savingsValue === null && point.value === null,
      ),
    ).toBe(true);
  });
  it("supports separate savings and individual histories without adding the savings line twice", () => {
    const savings = financeHistoryPoints(report().history, "savings");
    expect(savings[0].value).toBe(70000);
    expect(savings[0].savingsValue).toBeNull();
    expect(savings[0].expected).toBe(2);
    const current = financeHistoryPoints(report().history, "1");
    expect(current.at(-1)?.value).toBe(5029);
    expect(current[0].expected).toBe(1);
  });
  it("handles a future account opening, confirmed zero and negative current balances", () => {
    const current = { ...accounts[0] };
    const savings = { ...accounts[1], openingDate: "2025-02-01" };
    const data = [
      { ...observations[0], balanceCents: 0 },
      { ...observations[1], date: "2025-02-01", balanceCents: 100 },
      { ...observations[3], balanceCents: -100 },
    ];
    const history = dashboard(
      [current, savings],
      data,
      "all",
      "2025-03-01",
    ).history;
    const points = financeHistoryPoints(history, "total");
    expect(points[0].value).toBe(0);
    expect(points[0].savingsValue).toBeNull();
    expect(points.find((point) => point.date === "2025-02-01")?.value).toBe(0);
    expect(points.find((point) => point.date === "2025-02-01")?.savingsValue).toBe(100);
    expect(financeHistoryPoints(history, "2")[0].value).toBeNull();
  });
});
