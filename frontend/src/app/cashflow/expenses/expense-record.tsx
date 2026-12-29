"use client";

import { FileText, Trash2 } from "lucide-react";
import { useState } from "react";
import type { CashflowExpense } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatDate, formatEuro } from "../cashflow-format";
import { DocumentWindow } from "../document-window";
import { EditButton, RecordWindow } from "../record-window";
import { categoryOf, expenseMoment } from "./expense-utils";

/** What is known about an expense, with its receipt. */
export function ExpenseRecord({ expense, onClose, onEdit, onRemove }: {
  expense: CashflowExpense;
  onClose: () => void;
  onEdit: () => void;
  onRemove: () => void;
}) {
  /** Takes the place of the record until it is closed, so there is one window at a time. */
  const [showsReceipt, setShowsReceipt] = useState(false);

  if (showsReceipt && expense.receiptPdfPath) {
    return (
      <DocumentWindow
        title={expense.description}
        path={expense.receiptPdfPath}
        fileName={expense.receiptPdfName || t("Bon.pdf")}
        onClose={() => setShowsReceipt(false)}
      />
    );
  }
  return (
    <RecordWindow
      title={expense.description}
      onClose={onClose}
      facts={[
        { label: t("cashflow.amount"), value: formatEuro(expense.amount) },
        { label: t("Datum"), value: formatDate(expenseMoment(expense)) },
        { label: t("Categorie"), value: categoryOf(expense) },
        { label: t("Handelsnaam"), value: expense.tradeNameDisplay },
        { label: t("cashflow.notes"), value: expense.notes },
        !expense.receiptPdfPath && { label: t("cashflow.receipt"), value: t("cashflow.noReceipt") },
      ]}
      actions={[
        expense.receiptPdfPath && { icon: FileText, label: t("Bon bekijken"), onSelect: () => setShowsReceipt(true) },
        { icon: Trash2, label: t("Verwijderen"), danger: true, onSelect: onRemove },
      ]}
      footer={<EditButton onClick={onEdit} />}
    />
  );
}
