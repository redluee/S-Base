import { describe, expect, it } from "bun:test";
import type { CashflowClient } from "@/lib/api";
import { t } from "@/lib/lang";
import { clientGap, isTermPassed, lineSummary, numberSummary, periodSummary, senderGap, statusSummary } from "./form-summaries";
import { type InvoiceLine, type InvoiceValues, newLine } from "./invoice-form-utils";

const plain = (text: string | undefined) => text?.replace(/\s/g, " ");
const line = (over: Partial<InvoiceLine> = {}): InvoiceLine => ({ ...newLine(75), taskDescription: "Werk", ...over });
const values: InvoiceValues = {
  clientId: 3,
  projectId: "",
  tradeNameId: 1,
  invoiceNumber: "2026-014",
  name: "",
  dateCreated: "2026-11-05",
  dateService: "",
  automaticPeriod: true,
  status: "draft",
  datePaid: "",
  isKor: true,
};
const NONE: ReadonlySet<string> = new Set();
const gap = (...names: string[]) => new Set(names.map((name) => `cashflow.missing.${name}`));

describe("lineSummary", () => {
  it("says what and how much", () => {
    const { title, meta } = lineSummary(line({ quantity: 24 }), true);
    expect([title, plain(meta)]).toEqual(["Werk", "24 uur × € 75,00"]);
  });

  it("counts a line without a number as one, as it is charged", () => {
    expect(plain(lineSummary(line(), true).meta)).toBe("1 uur × € 75,00");
  });

  it("only misses a description where nothing else says what it is", () => {
    const without = { taskDescription: " ", quantity: 2, unitPrice: 0.23, typedPrice: true } as const;
    expect(lineSummary(line(without), true)).toMatchObject({ title: t("cashflow.descriptionMissing"), missing: true });
    expect(lineSummary(line({ ...without, type: "travel_costs" }), true)).toMatchObject({ title: "Reiskosten", missing: false });
    expect(lineSummary(line({ taskDescription: "", type: "discount", discountValue: 10 }), true)).toEqual({ title: "Korting 10%", meta: "", missing: false });
  });

  it("names the btw only without the KOR and when it is not the usual rate", () => {
    const meta = (vatRate: InvoiceLine["vatRate"], isKor: boolean) => plain(lineSummary(line({ quantity: 2, vatRate }), isKor).meta);
    expect(meta(21, false)).toBe("2 uur × € 75,00");
    expect(meta(9, false)).toBe("2 uur × € 75,00 · 9% btw");
    expect(meta(null, false)).toBe("2 uur × € 75,00 · geen btw");
    expect(meta(9, true)).toBe("2 uur × € 75,00");
  });

  it("does not judge a line that is still blank", () => {
    expect(lineSummary({ ...newLine(75), date: "2026-11-05" }, true)).toEqual({ title: t("cashflow.newLine"), meta: "", missing: false });
  });
});

describe("clientGap", () => {
  const client = { email: null } as CashflowClient;
  it("asks for an address to mail to only for as long as the invoice was not sent", () => {
    expect(clientGap(client, NONE, "draft")).toBe(t("cashflow.emailMissing"));
    expect(clientGap(client, NONE, "sent")).toBe("");
    expect(clientGap(client, gap("clientAddress"), "draft")).toBe(t("cashflow.addressAndEmailMissing"));
    expect(clientGap(client, gap("clientAddress"), "paid")).toBe(t("cashflow.addressMissing"));
  });

  it("says nothing before a client is chosen", () => {
    expect(clientGap(undefined, gap("clientAddress"), "draft")).toBe("");
  });
});

describe("numberSummary", () => {
  const due = Date.UTC(2026, 10, 19);
  it("shows the number and the date", () => {
    expect(numberSummary(values, due, NONE, new Date("2026-11-19T20:00:00Z"))).toEqual({ value: "2026-014 · 5 nov", attention: undefined });
    expect(numberSummary({ ...values, status: "paid" }, due, NONE, new Date("2027-01-02")).value).toBe("2026-014 · 5 nov 2026");
  });

  it("points at a draft that would be late at once, not at an invoice that was sent", () => {
    const after = new Date("2026-11-20T08:00:00Z");
    expect(numberSummary(values, due, NONE, after).attention).toBe(t("cashflow.termPassed"));
    expect(isTermPassed("sent", due, after)).toBe(false);
    expect(isTermPassed("draft", null, after)).toBe(false);
  });

  it("points at what is missing first", () => {
    expect(numberSummary(values, null, gap("date")).attention).toBe(t("cashflow.dateMissing"));
    expect(numberSummary(values, null, gap("date", "number")).attention).toBe(t("cashflow.numberMissing"));
  });
});

describe("periodSummary", () => {
  it("follows from the lines", () => {
    const lines = [line({ date: "2026-11-01" }), line({ date: "2026-11-18" }), line({ type: "discount", discountValue: 5 }), newLine(75)];
    expect(periodSummary(values, lines, null).value).toBe("1 nov 2026 – 18 nov 2026");
    expect(periodSummary(values, [lines[0]], null).value).toBe("1 nov 2026");
    expect(periodSummary(values, [newLine(75)], null).value).toBe(t("cashflow.periodFromLines"));
  });

  it("points at a line without a date, but not at the one that is being filled in", () => {
    const lines = [line({ date: "2026-11-01" }), line()];
    expect(periodSummary(values, lines, null).attention).toBe("Regel 2 zonder datum");
    expect(periodSummary(values, lines, lines[1].localId).attention).toBeUndefined();
  });

  it("misses the date when a fixed one was chosen but not filled in", () => {
    expect(periodSummary({ ...values, automaticPeriod: false }, [line()], null).attention).toBe(t("cashflow.missing"));
    expect(periodSummary({ ...values, automaticPeriod: false, dateService: "2026-11-02" }, [line()], null)).toEqual({ value: "2 nov 2026" });
  });
});

describe("statusSummary", () => {
  const mailedAt = Date.UTC(2026, 10, 5, 12);
  it("tells when it was mailed last", () => {
    expect(statusSummary(values, null).value).toBe("Concept");
    expect(statusSummary({ ...values, status: "sent" }, { mailedAt, remindedAt: null }).value).toBe("Openstaand · verstuurd 5 nov");
    expect(statusSummary({ ...values, status: "sent" }, { mailedAt, remindedAt: mailedAt + 20 * 864e5 }).value).toBe("Openstaand · herinnering 25 nov");
  });

  it("tells when it was paid, or misses that", () => {
    expect(statusSummary({ ...values, status: "paid", datePaid: "2026-11-20" }, null).value).toBe("Betaald · 20 nov 2026");
    expect(statusSummary({ ...values, status: "paid" }, null).attention).toBe(t("cashflow.paidDateMissing"));
  });
});

describe("senderGap", () => {
  it("names the first thing that is missing", () => {
    expect(senderGap(values, NONE)).toBeUndefined();
    expect(senderGap(values, gap("iban", "senderAddress"))).toBe(t("cashflow.noIban"));
    expect(senderGap(values, gap("vatNumber"))).toBe(t("cashflow.vatNumberMissing"));
    expect(senderGap(values, gap("kor", "vatNumber"))).toBe(t("cashflow.overKor"));
  });

  it("waits with a missing sender until a client is chosen", () => {
    expect(senderGap({ ...values, clientId: "" }, gap("sender"))).toBeUndefined();
    expect(senderGap(values, gap("sender"))).toBe(t("cashflow.noTradeName"));
  });
});
