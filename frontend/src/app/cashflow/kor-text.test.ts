import { describe, expect, it } from "bun:test";
import { exceedsKor, korHint, korNotice } from "./kor-text";

const now = new Date("2026-12-29T09:00:00Z");
const invoice = { isKor: true, turnoverBefore: 15_000, total: 1000, vatTotal: 0, dateCreated: Date.UTC(2026, 10, 5) };
const plain = (text: string) => text.replace(/\s/g, " ");
const crossedBy = { id: 7, invoiceNumber: "2026-018" };
const kor = (turnover: number, isActive = true) => ({ isActive, years: [{ year: 2025, turnover: 30_000, crossedBy }, { year: 2026, turnover, crossedBy: turnover > 20_000 ? crossedBy : null }] });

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

describe("korNotice", () => {
  it("speaks up from € 16.000 of this year", () => {
    expect(korNotice(kor(15_999), now)).toBeNull();
    expect(korNotice(kor(17_500), now)).toEqual({ level: "near", year: 2026, turnover: 17_500, distance: 2500, crossedBy: null });
    expect(korNotice(kor(20_500), now)).toMatchObject({ level: "over", distance: 500, crossedBy });
  });

  it("starts again in a new year and is silent without the KOR", () => {
    expect(korNotice(kor(20_500), new Date("2027-01-02T09:00:00Z"))).toBeNull();
    expect(korNotice(kor(20_500, false), now)).toBeNull();
  });
});
