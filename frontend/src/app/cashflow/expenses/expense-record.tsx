"use client";

import { Building2, Calendar, NotebookPen, ReceiptText, Tag, Trash2 } from "lucide-react";
import { useState } from "react";
import type { CashflowExpense } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatDate, formatEuro } from "../cashflow-format";
import { DocumentWindow } from "../document-window";
import type { Look } from "../hues";
import { IconTile } from "../icon-tile";
import { EditButton, RecordWindow } from "../record-window";
import { categoryOf, expenseMoment } from "./expense-utils";

/** What is known about an expense, with its receipt. */
export function ExpenseRecord({ expense, look, onClose, onEdit, onRemove }: {
  expense: CashflowExpense;
  /** Of its category. */
  look: Look;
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
      lead={<IconTile {...look} size="lg" className="animate-cf-pop" />}
      subtitle={formatEuro(expense.amount)}
      onClose={onClose}
      facts={[
        { icon: Calendar, label: t("Datum"), value: formatDate(expenseMoment(expense)) },
        { icon: Tag, label: t("Categorie"), value: categoryOf(expense) },
        { icon: Building2, label: t("Handelsnaam"), value: expense.tradeNameDisplay },
        { icon: NotebookPen, label: t("cashflow.notes"), value: expense.notes },
        !expense.receiptPdfPath && { icon: ReceiptText, label: t("cashflow.receipt"), value: t("cashflow.noReceipt") },
      ]}
      actions={[
        expense.receiptPdfPath && { icon: ReceiptText, hue: "violet", label: t("Bon bekijken"), onSelect: () => setShowsReceipt(true) },
        { icon: Trash2, label: t("Verwijderen"), danger: true, onSelect: onRemove },
      ]}
      footer={<EditButton onClick={onEdit} />}
    />
  );
}
