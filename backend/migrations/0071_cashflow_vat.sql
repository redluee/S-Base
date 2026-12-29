ALTER TABLE `cashflow_invoice_lines` ADD `vat_rate` integer;--> statement-breakpoint
ALTER TABLE `cashflow_invoices` ADD `vat_total` real DEFAULT 0 NOT NULL;