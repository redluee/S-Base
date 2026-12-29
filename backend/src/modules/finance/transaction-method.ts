import type { FinanceTransactionMethod } from "../../shared/finance";

const ING_CODES: Record<string, FinanceTransactionMethod> = {
  AC: "transferForm",
  BA: "terminal",
  DV: "misc",
  FL: "branchTransfer",
  GM: "cashMachine",
  ID: "ideal",
  IC: "directDebit",
  GT: "onlineBanking",
  PK: "branchWithdrawal",
  OV: "transfer",
  PO: "transfer",
  VZ: "transfer",
  ST: "deposit",
  GF: "misc",
};

const ING_NAMES: Record<string, FinanceTransactionMethod> = {
  acceptgiro: "transferForm",
  "transfer form": "transferForm",
  betaalautomaat: "terminal",
  "payment terminal": "terminal",
  diversen: "misc",
  various: "misc",
  miscellaneous: "misc",
  filiaalboeking: "branchTransfer",
  "branch transfer": "branchTransfer",
  geldautomaat: "cashMachine",
  "cash machine": "cashMachine",
  incasso: "directDebit",
  "sepa direct debit": "directDebit",
  "direct debit": "directDebit",
  "online bankieren": "onlineBanking",
  "online banking": "onlineBanking",
  "opname kantoor": "branchWithdrawal",
  "branch withdrawal": "branchWithdrawal",
  overschrijving: "transfer",
  transfer: "transfer",
  storting: "deposit",
  deposit: "deposit",
};

export function ingMethod(code: string, name: string): FinanceTransactionMethod | null {
  const label = name.trim().toLowerCase();
  if (label.includes("ideal")) return "ideal";
  if (label.includes("wero")) return "wero";
  return ING_CODES[code.trim().toUpperCase()] ?? ING_NAMES[label] ?? null;
}

export function isoMethod(domain: string, family: string, subFamily: string): FinanceTransactionMethod | null {
  if (domain !== "PMNT") return null;
  if (subFamily === "CWDL") return family === "CNTR" ? "branchWithdrawal" : "cashMachine";
  if (subFamily === "CDPT") return "deposit";
  if (family === "CCRD") return subFamily === "POSD" ? "terminal" : null;
  if (family === "RDDT" || family === "IDDT") return "directDebit";
  if (family === "ICDT" || family === "RCDT") return "transfer";
  return null;
}
