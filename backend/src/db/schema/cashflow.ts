import { sqliteTable, text, integer, real } from "drizzle-orm/sqlite-core";
import { sql } from "drizzle-orm";
import { users } from "./auth";
import {
  DEFAULT_PAYMENT_TERM_DAYS,
  DISCOUNT_TYPES,
  INVOICE_LINE_TYPES,
  INVOICE_STATUSES,
  type VatRate,
} from "../../shared/cashflow";

export const cashflowTradeNames = sqliteTable("cashflow_trade_names", {
  id: integer("id").primaryKey({ autoIncrement: true }),
  userId: integer("user_id")
    .notNull()
    .references(() => users.userId, { onDelete: "cascade" }),
  displayName: text("display_name").notNull(),
  address: text("address"),
  iban: text("iban"),
  kvkNumber: text("kvk_number"),
  vatNumber: text("vat_number"),
  createdAt: text("created_at").notNull().default(sql`CURRENT_TIMESTAMP`),
});

export const cashflowSettings = sqliteTable("cashflow_settings", {
  userId: integer("user_id")
    .primaryKey()
    .references(() => users.userId, { onDelete: "cascade" }),
  usesKor: integer("uses_kor", { mode: "boolean" }).notNull(),
});

export const cashflowClients = sqliteTable("cashflow_clients", {
  id: integer("id").primaryKey({ autoIncrement: true }),
  userId: integer("user_id")
    .notNull()
    .references(() => users.userId, { onDelete: "cascade" }),
  name: text("name").notNull(),
  address: text("address"),
  email: text("email"),
  kvkNumber: text("kvk_number"),
  standardRate: real("standard_rate"),
  paymentTermDays: integer("payment_term_days").notNull().default(DEFAULT_PAYMENT_TERM_DAYS),
  contractPdfPath: text("contract_pdf_path"),
  contractPdfName: text("contract_pdf_name"),
  createdAt: text("created_at").notNull().default(sql`CURRENT_TIMESTAMP`),
});

export const cashflowProjects = sqliteTable("cashflow_projects", {
  id: integer("id").primaryKey({ autoIncrement: true }),
  clientId: integer("client_id")
    .notNull()
    .references(() => cashflowClients.id, { onDelete: "cascade" }),
  tradeNameId: integer("trade_name_id").references(() => cashflowTradeNames.id, { onDelete: "set null" }),
  name: text("name").notNull(),
  description: text("description"),
  location: text("location"),
  createdAt: text("created_at").notNull().default(sql`CURRENT_TIMESTAMP`),
});

export const cashflowInvoices = sqliteTable("cashflow_invoices", {
  id: integer("id").primaryKey({ autoIncrement: true }),
  clientId: integer("client_id")
    .notNull()
    .references(() => cashflowClients.id, { onDelete: "cascade" }),
  projectId: integer("project_id").references(() => cashflowProjects.id, { onDelete: "set null" }),
  tradeNameId: integer("trade_name_id").references(() => cashflowTradeNames.id, { onDelete: "set null" }),
  invoiceNumber: text("invoice_number").notNull(),
  name: text("name"),
  dateCreated: integer("date_created"),
  dateService: integer("date_service"),
  paymentDueDate: integer("payment_due_date"),
  datePaid: integer("date_paid"),
  status: text("status", { enum: INVOICE_STATUSES }).notNull().default("draft"),
  isKor: integer("is_kor", { mode: "boolean" }).notNull().default(true),
  vatTotal: real("vat_total").notNull().default(0),
  mailedAt: integer("mailed_at"),
  remindedAt: integer("reminded_at"),
  changedAt: integer("changed_at"),
  createdAt: text("created_at").notNull().default(sql`CURRENT_TIMESTAMP`),
});

export const cashflowInvoiceLines = sqliteTable("cashflow_invoice_lines", {
  id: integer("id").primaryKey({ autoIncrement: true }),
  invoiceId: integer("invoice_id")
    .notNull()
    .references(() => cashflowInvoices.id, { onDelete: "cascade" }),
  date: integer("date"),
  taskDescription: text("task_description").notNull(),
  quantity: real("quantity").notNull().default(1),
  unitPrice: real("unit_price").notNull().default(0),
  totalCost: real("total_cost").notNull().default(0),
  type: text("type", { enum: INVOICE_LINE_TYPES }).notNull().default("hours"),
  discountType: text("discount_type", { enum: DISCOUNT_TYPES }),
  discountValue: real("discount_value"),
  vatRate: integer("vat_rate").$type<VatRate>(),
});

export const cashflowExpenses = sqliteTable("cashflow_expenses", {
  id: integer("id").primaryKey({ autoIncrement: true }),
  userId: integer("user_id")
    .notNull()
    .references(() => users.userId, { onDelete: "cascade" }),
  description: text("description").notNull(),
  category: text("category"),
  amount: real("amount").notNull(),
  date: integer("date"),
  tradeNameId: integer("trade_name_id").references(() => cashflowTradeNames.id, { onDelete: "set null" }),
  receiptPdfPath: text("receipt_pdf_path"),
  receiptPdfName: text("receipt_pdf_name"),
  notes: text("notes"),
  createdAt: text("created_at").notNull().default(sql`CURRENT_TIMESTAMP`),
});
