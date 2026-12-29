import { describe, expect, it } from "bun:test";
import { type BrowserNavigation, isPreviousPage, lastAddress, rememberQuery } from "./way-back";

const historyOf = (urls: string[], index = urls.length - 1): BrowserNavigation => ({
  currentEntry: { index },
  entries: () => urls.map((url) => ({ url })),
  traverseTo: () => {},
  addEventListener: () => {},
  removeEventListener: () => {},
});
const LIST = "https://voorbeeld.test/cashflow/invoices";

describe("the way back to a list", () => {
  it("keeps the filters a list had", () => {
    expect(lastAddress("/cashflow/invoices")).toBe("/cashflow/invoices");
    rememberQuery("/cashflow/invoices", "status=open");
    expect(lastAddress("/cashflow/invoices")).toBe("/cashflow/invoices?status=open");
    rememberQuery("/cashflow/invoices", "");
    expect(lastAddress("/cashflow/invoices")).toBe("/cashflow/invoices");
  });

  it("knows whether a page is the one before this one, whatever its filters", () => {
    expect(isPreviousPage("/cashflow/invoices", historyOf([`${LIST}?q=jansen`, `${LIST}/3`]))).toBe(true);
    expect(isPreviousPage("/cashflow/invoices", historyOf([LIST, `${LIST}/3`, `${LIST}/new?edit=3`]))).toBe(false);
    expect(isPreviousPage("/cashflow/invoices", historyOf([LIST, `${LIST}/3`], 0))).toBe(false);
  });
});
