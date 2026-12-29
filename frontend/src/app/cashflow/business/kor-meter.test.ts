import { describe, expect, it } from "bun:test";
import { korMeter, korState } from "./kor-meter";

const years = [
  { year: 2025, turnover: 24_000 },
  { year: 2026, turnover: 5_000 },
];

describe("korMeter", () => {
  it("shows how much of the limit is used this year", () => {
    expect(korMeter({ years, notice: null }, 2026)).toMatchObject({ year: 2026, level: "ok", hue: "green", distance: 15_000, percentage: 25 });
  });

  it("starts at nothing in a year without invoices", () => {
    expect(korMeter({ years, notice: null }, 2027)).toMatchObject({ turnover: 0, distance: 20_000, percentage: 0 });
  });

  it("stays at last year while invoices of then still lack their btw", () => {
    const notice = { level: "over" as const, year: 2025, turnover: 24_000, withoutVat: [{ id: 1, invoiceNumber: "2025-001" }] };
    expect(korMeter({ years, notice }, 2026)).toMatchObject({ year: 2025, level: "over", hue: "danger", distance: 4_000, percentage: 100 });
  });

  it("does not go below zero after more was credited than charged", () => {
    expect(korMeter({ years: [{ year: 2026, turnover: -50 }], notice: null }, 2026).percentage).toBe(0);
  });
});

it("korState: a KOR that is switched on ends when the limit is passed", () => {
  expect(korState({ usesKor: true, isActive: true })).toBe("on");
  expect(korState({ usesKor: true, isActive: false })).toBe("ended");
  expect(korState({ usesKor: false, isActive: false })).toBe("off");
});
