import { describe, expect, it } from "bun:test";
import { financeTabDirection, financeTabHref, financeTabs, parseFinanceTab } from "./finance-tabs";

describe("Finance tabs", () => {
  it("parses current and legacy tabs", () => {
    expect(parseFinanceTab(null)).toBe("overview");
    expect(parseFinanceTab("")).toBe("overview");
    for (const tab of financeTabs) expect(parseFinanceTab(tab)).toBe(tab);
    expect(parseFinanceTab("transactions")).toBe("activity");
    expect(parseFinanceTab("import")).toBe("settings");
    expect(parseFinanceTab("nope")).toBe("overview");
    expect(parseFinanceTab("toString")).toBe("overview");
  });
  it("builds hrefs that parse back to the same tab", () => {
    expect(financeTabHref("overview")).toBe("/finance");
    expect(financeTabHref("accounts")).toBe("/finance?tab=accounts");
    for (const tab of financeTabs)
      expect(parseFinanceTab(new URL(financeTabHref(tab), "http://localhost").searchParams.get("tab"))).toBe(tab);
  });
  it("slides in the direction of the tab order", () => {
    expect(financeTabDirection("overview", "settings")).toBe(1);
    expect(financeTabDirection("accounts", "activity")).toBe(-1);
    expect(financeTabDirection("activity", "activity")).toBe(1);
  });
});
