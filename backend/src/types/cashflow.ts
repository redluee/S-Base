import type { CashflowClients } from "../modules/cashflow/cashflow-clients";
import type { CashflowDashboardStats } from "../modules/cashflow/cashflow-dashboard";
import type { CashflowExpenses } from "../modules/cashflow/cashflow-expenses";
import type { CashflowInvoices } from "../modules/cashflow/cashflow-invoices";
import type { CashflowKor } from "../modules/cashflow/cashflow-kor";
import type { CashflowProjects } from "../modules/cashflow/cashflow-projects";
import type { CashflowTradeNames } from "../modules/cashflow/cashflow-trade-names";

export type { CashflowDashboardStats };
export type {
  ClientInput,
  ExpenseInput,
  InvoiceInput,
  InvoiceLineInput,
  ProjectInput,
  TradeNameInput,
} from "../modules/cashflow/cashflow-types";
export type CashflowTradeName = ReturnType<CashflowTradeNames["list"]>[number];
export type CashflowClient = ReturnType<CashflowClients["list"]>[number];
export type CashflowProject = ReturnType<CashflowProjects["list"]>[number];
export type CashflowProjectDetail = ReturnType<CashflowProjects["getById"]>;
export type CashflowInvoiceSummary = ReturnType<CashflowInvoices["list"]>[number];
export type CashflowInvoiceFull = ReturnType<CashflowInvoices["getById"]>;
export type CashflowKorStatus = ReturnType<CashflowKor["status"]>;
export type CashflowExpense = ReturnType<CashflowExpenses["getById"]>;
