import { describe, expect, it } from "bun:test";
import {
  BUDGET_STEP_CENTS,
  budgetMonthlyTotal,
  createDebouncer,
  budgetInputText,
  holdProgress,
  matchesConfirmWord,
  parseBudgetInput,
  stepBudget,
} from "./finance-settings";

describe("Budget stepping", () => {
  it("steps by €50 and never goes below zero", () => {
    expect(stepBudget(300000, 1)).toBe(300000 + BUDGET_STEP_CENTS);
    expect(stepBudget(300000, -1)).toBe(295000);
    expect(stepBudget(2000, -1)).toBe(0);
    expect(stepBudget(0, -1)).toBe(0);
  });
  it("starts at €50 from no budget and keeps no budget when lowering", () => {
    expect(stepBudget(null, 1)).toBe(5000);
    expect(stepBudget(null, -1)).toBeNull();
  });
});

describe("Budget input", () => {
  it("formats whole euros without decimals and keeps cents otherwise", () => {
    expect(budgetInputText(null)).toBe("");
    expect(budgetInputText(300000)).toBe("3000");
    expect(budgetInputText(300050)).toBe("3000,50");
  });
  it("parses empty as no budget and accepts euro signs, spaces, commas and points", () => {
    expect(parseBudgetInput("  ")).toBeNull();
    expect(parseBudgetInput("€ 3000")).toBe(300000);
    expect(parseBudgetInput("12,5")).toBe(1250);
    expect(parseBudgetInput("12.50")).toBe(1250);
  });
  it("rejects negative and malformed amounts", () => {
    expect(() => parseBudgetInput("-5")).toThrow("finance.budget.nonnegative");
    expect(() => parseBudgetInput("abc")).toThrow("finance.invalidMoney");
  });
});

describe("Hold to confirm", () => {
  it("reports clamped progress", () => {
    expect(holdProgress(null, 5000)).toBe(0);
    expect(holdProgress(1000, 2000)).toBe(0.5);
    expect(holdProgress(1000, 9000)).toBe(1);
    expect(holdProgress(1000, 500)).toBe(0);
  });
  it("matches the confirm word case-insensitively", () => {
    expect(matchesConfirmWord(" verwijderen ", "VERWIJDEREN")).toBe(true);
    expect(matchesConfirmWord("VERWIJDER", "VERWIJDEREN")).toBe(false);
  });
});

describe("Budget month total", () => {
  it("adds fixed costs to the budget and has no total without a budget", () => {
    expect(budgetMonthlyTotal(300050, 4599)).toBe(304649);
    expect(budgetMonthlyTotal(null, 4599)).toBeNull();
  });
});

describe("Debounced save", () => {
  function fakeTimers() {
    const queue = new Map<number, () => void>();
    let id = 0;
    return {
      queue,
      timers: {
        set: (run: () => void) => {
          queue.set(++id, run);
          return id;
        },
        clear: (handle: unknown) => {
          queue.delete(handle as number);
        },
      },
      fire: () => {
        for (const [key, run] of [...queue]) {
          queue.delete(key);
          run();
        }
      },
    };
  }

  it("runs only the latest value after the delay", () => {
    const fake = fakeTimers();
    const saved: string[] = [];
    const debouncer = createDebouncer<string>((value) => saved.push(value), 800, fake.timers);
    debouncer.schedule("1");
    debouncer.schedule("12");
    expect(fake.queue.size).toBe(1);
    fake.fire();
    expect(saved).toEqual(["12"]);
    expect(debouncer.pending()).toBe(false);
  });
  it("flushes a pending value immediately (unmount, hidden tab) and only once", () => {
    const fake = fakeTimers();
    const saved: string[] = [];
    const debouncer = createDebouncer<string>((value) => saved.push(value), 800, fake.timers);
    debouncer.schedule("3000");
    expect(debouncer.pending()).toBe(true);
    debouncer.flush();
    debouncer.flush();
    fake.fire();
    expect(saved).toEqual(["3000"]);
    expect(fake.queue.size).toBe(0);
  });
  it("drops the pending value on cancel", () => {
    const fake = fakeTimers();
    const saved: string[] = [];
    const debouncer = createDebouncer<string>((value) => saved.push(value), 800, fake.timers);
    debouncer.schedule("5");
    debouncer.cancel();
    debouncer.flush();
    fake.fire();
    expect(saved).toEqual([]);
  });
});
