import { today } from "@backend/shared/dates";
import type { CashflowClient, CashflowInvoiceFull } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatDate } from "../../cashflow-format";
import { getServicePeriod } from "../../cashflow-service-period";
import { describeLine, vatNote } from "../invoice-utils";
import { type InvoiceLine, type InvoiceValues, isBlankLine, toLineInput, toTs } from "./invoice-form-utils";

/** What a folded part of the form says: what is filled in, or what needs a look. */
export interface Summary {
  value?: string;
  attention?: string;
}

/** The keys of `invoiceWarnings`: what is still missing on the invoice. */
export type Gaps = ReadonlySet<string>;

const facts = (...parts: (string | false | null | undefined)[]) => parts.filter(Boolean).join(" · ");

/** The first of these that applies. */
const firstOf = (...reasons: [boolean, string][]) => reasons.find(([applies]) => applies)?.[1];

/** A folded line: what it is, and how much. A discount without a description is called by its height. */
export function lineSummary(line: InvoiceLine, isKor: boolean): { title: string; meta: string; missing: boolean } {
  const title = line.taskDescription.trim();
  if (isBlankLine(line)) return { title: t("cashflow.newLine"), meta: "", missing: false };
  const { quantity, unitPrice, discountType, discountValue } = toLineInput(line);
  const described = describeLine({
    type: line.type,
    // As it is charged: no number means one.
    quantity: quantity ?? 1,
    unitPrice: unitPrice ?? 0,
    discountType: discountType ?? null,
    discountValue: discountValue ?? null,
  });
  const amount = facts(described, !isKor && vatNote(line));
  if (title) return { title, meta: amount, missing: false };
  if (line.type === "discount") return { title: amount, meta: "", missing: false };
  if (line.type === "travel_costs") return { title: t("Reiskosten"), meta: amount, missing: false };
  return { title: t("cashflow.descriptionMissing"), meta: amount, missing: true };
}

/** What this client still misses to get the invoice. An address to mail to only matters until it was sent. */
export function clientGap(client: CashflowClient | undefined, gaps: Gaps, status: InvoiceValues["status"]): string {
  if (!client) return "";
  const noAddress = gaps.has("cashflow.missing.clientAddress");
  const noEmail = status === "draft" && !client.email?.trim();
  const key = firstOf(
    [noAddress && noEmail, "cashflow.addressAndEmailMissing"],
    [noAddress, "cashflow.addressMissing"],
    [noEmail, "cashflow.emailMissing"],
  );
  return key ? t(key) : "";
}

/** A draft that would already be late on the day it is sent. */
export const isTermPassed = (status: InvoiceValues["status"], paymentDueDate: number | null, now = new Date()) =>
  status === "draft" && paymentDueDate !== null && today(new Date(paymentDueDate)) < today(now);

export function numberSummary(values: InvoiceValues, paymentDueDate: number | null, gaps: Gaps, now = new Date()): Summary {
  const attention = firstOf(
    [gaps.has("cashflow.missing.number"), "cashflow.numberMissing"],
    [gaps.has("cashflow.missing.date"), "cashflow.dateMissing"],
    [isTermPassed(values.status, paymentDueDate, now), "cashflow.termPassed"],
  );
  // The year is only said when it is another one, so number and date fit next to each other on a phone.
  const style = values.dateCreated.slice(0, 4) === today(now).slice(0, 4) ? "day" : "short";
  return {
    value: facts(values.invoiceNumber.trim(), values.dateCreated && formatDate(toTs(values.dateCreated), style)),
    attention: attention && t(attention),
  };
}

/** `openLine` is still being filled in, so its date is not missed yet. */
export function periodSummary(values: InvoiceValues, lines: InvoiceLine[], openLine: string | null): Summary {
  if (!values.automaticPeriod) {
    return values.dateService ? { value: formatDate(toTs(values.dateService)) } : { attention: t("cashflow.missing") };
  }
  const isUndated = (line: InvoiceLine) => !isBlankLine(line) && line.type !== "discount" && !line.date;
  const undated = lines.findIndex((line) => isUndated(line) && line.localId !== openLine);
  if (undated >= 0) return { attention: t("cashflow.lineWithoutDate", { position: String(undated + 1) }) };
  const filled = lines.filter((line) => !isBlankLine(line));
  const period = getServicePeriod({ lines: filled.map(({ date, type }) => ({ date: toTs(date), type })) });
  if (!period) return { value: t("cashflow.periodFromLines") };
  const days = [...new Set([period.start, period.end])].map((day) => formatDate(day));
  return { value: days.join(" – ") };
}

export const STATUS_NAMES: Record<InvoiceValues["status"], string> = { draft: "Concept", sent: "Openstaand", paid: "Betaald" };

/** When a mail about it last went out, in a few words. */
function lastMail({ mailedAt, remindedAt }: Pick<CashflowInvoiceFull, "mailedAt" | "remindedAt">): string {
  if (remindedAt && remindedAt > (mailedAt ?? 0)) return t("cashflow.remindedOn", { date: formatDate(remindedAt, "day") });
  return mailedAt ? t("cashflow.mailedShort", { date: formatDate(mailedAt, "day") }) : "";
}

export function statusSummary(values: InvoiceValues, saved: Pick<CashflowInvoiceFull, "mailedAt" | "remindedAt"> | null): Summary {
  const name = t(STATUS_NAMES[values.status]);
  if (values.status !== "paid") return { value: facts(name, saved && lastMail(saved)) };
  return values.datePaid ? { value: facts(name, formatDate(toTs(values.datePaid))) } : { attention: t("cashflow.paidDateMissing") };
}

/** What misses about the sender. Until a client is chosen nobody has to be it: that often follows from the client. */
export function senderGap(values: InvoiceValues, gaps: Gaps): string | undefined {
  const key = firstOf(
    [gaps.has("cashflow.missing.sender"), "cashflow.noTradeName"],
    [gaps.has("cashflow.missing.iban"), "cashflow.noIban"],
    [gaps.has("cashflow.missing.senderAddress"), "cashflow.addressMissing"],
    [gaps.has("cashflow.missing.kor"), "cashflow.overKor"],
    [gaps.has("cashflow.missing.vatNumber"), "cashflow.vatNumberMissing"],
  );
  return values.clientId && key ? t(key) : undefined;
}
