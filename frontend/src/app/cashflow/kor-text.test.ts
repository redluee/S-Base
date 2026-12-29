import { describe, expect, it } from "bun:test";
import { exceedsKor, korHint } from "./kor-text";

const invoice = { isKor: true, turnoverBefore: 15_000, total: 1000, vatTotal: 0, dateCreated: Date.UTC(2026, 10, 5) };
const plain = (text: string) => text.replace(/\s/g, " ");

describe("exceedsKor", () => {
  it("is about the invoice that goes over the limit and the ones after it", () => {
    expect(exceedsKor(invoice)).toBe(false);
    expect(exceedsKor({ ...invoice, total: 5000 })).toBe(false);
    expect(exceedsKor({ ...invoice, total: 5000.01 })).toBe(true);
    expect(exceedsKor({ ...invoice, turnoverBefore: 21_000 })).toBe(true);
  });

  it("leaves a credit invoice and an invoice with btw alone", () => {
    expect(exceedsKor({ ...invoice, turnoverBefore: 21_000, total: -100 })).toBe(false);
    expect(exceedsKor({ ...invoice, turnoverBefore: 21_000, isKor: false })).toBe(false);
  });
});

describe("korHint", () => {
  it("says what is left with this invoice, or how far it is over", () => {
    expect(plain(korHint(invoice))).toContain("nog € 4.000,00 tot de grens van € 20.000,00 in 2026");
    expect(plain(korHint({ ...invoice, total: 6000 }))).toContain("€ 1.000,00 boven de grens");
  });
});
