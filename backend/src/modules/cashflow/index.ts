import { CashflowClients } from "./cashflow-clients";
import { CashflowDashboard } from "./cashflow-dashboard";
import { CashflowExpenses } from "./cashflow-expenses";
import { CashflowInvoiceEmail } from "./cashflow-invoice-email";
import { CashflowInvoiceWrites } from "./cashflow-invoice-writes";
import { CashflowInvoices } from "./cashflow-invoices";
import { CashflowKor } from "./cashflow-kor";
import { CashflowProjects } from "./cashflow-projects";
import { CashflowTradeNames } from "./cashflow-trade-names";

export class CashflowService {
  readonly tradeNames = new CashflowTradeNames();
  readonly clients = new CashflowClients();
  readonly projects = new CashflowProjects(this.clients, this.tradeNames);
  readonly invoices = new CashflowInvoices();
  readonly invoiceWrites = new CashflowInvoiceWrites(this.invoices, this.clients, this.projects, this.tradeNames);
  readonly invoiceEmail = new CashflowInvoiceEmail(this.invoices, this.clients);
  readonly expenses = new CashflowExpenses(this.tradeNames);
  readonly dashboard = new CashflowDashboard();
  readonly kor = new CashflowKor(this.invoiceWrites);
}
