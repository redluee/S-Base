"use client";

import { useState, useEffect, useRef } from "react";
import { t } from "@/lib/lang";
import { api } from "@/lib/api";
import type { CashflowExpense, CashflowTradeName } from "@/lib/api";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import {
  Receipt,
  Plus,
  Pencil,
  Trash2,
  Building2,
  FileText,
  Calendar,
  Tag,
  Search,
} from "lucide-react";
import { YearSelector } from "../year-selector";
import { formatDate, formatEuro } from "../cashflow-format";
import { DocumentModal } from "@/app/cashflow/document-modal";
import { ExpenseForm } from "./expense-form";
import { useActionError } from "@/lib/use-action-error";
import { ActionErrorScope } from "@/components/ui/action-error";
import { useConfirm } from "@/components/ui/confirm-dialog";
import { DEFAULT_EXPENSE_CATEGORY } from "@backend/shared/cashflow";
import { useServerState } from "@/lib/use-server-state";
import { IconAction } from "@/app/cashflow/icon-action";

export function ExpensesClient({
  initialItems,
  initialYear,
  tradeNames,
}: {
  initialItems: CashflowExpense[];
  initialYear: number;
  tradeNames: CashflowTradeName[];
}) {
  const actionError = useActionError();
  const { report, clear } = actionError;
  const { confirm, dialog } = useConfirm();
  const [items, setItems] = useServerState<CashflowExpense[]>(initialItems);
  const [loading, setLoading] = useState(false);
  const skipInitialFetch = useRef(true);
  const [saving, setSaving] = useState(false);
  const [showForm, setShowForm] = useState(false);
  const [editing, setEditing] = useState<CashflowExpense | null>(null);
  const [deleting, setDeleting] = useState<number | null>(null);
  const [viewingReceiptExpense, setViewingReceiptExpense] = useState<CashflowExpense | null>(null);

  const [selectedYear, setSelectedYear] = useState<number>(initialYear);
  const [categoryFilter, setCategoryFilter] = useState<string>("all");
  const [tradeNameFilter, setTradeNameFilter] = useState<string>("all");
  const [searchQuery, setSearchQuery] = useState("");

  useEffect(() => {
    if (skipInitialFetch.current) {
      skipInitialFetch.current = false;
      return;
    }
    let active = true;
    setLoading(true);
    clear();
    api.cashflow.expenses
      .list({ year: selectedYear })
      .then((res) => {
        if (active) setItems(res);
      })
      .catch((err) => {
        if (active) report(err, "cashflow.actionFailed");
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [selectedYear, setItems, report, clear]);

  async function handleSave(
    data: Omit<CashflowExpense, "id" | "userId" | "tradeNameDisplay" | "createdAt">
  ) {
    setSaving(true);
    try {
      if (editing) {
        const updated = await api.cashflow.expenses.update(editing.id, data);
        setItems((prev) => prev.map((i) => (i.id === editing.id ? updated : i)));
      } else {
        const created = await api.cashflow.expenses.create(data);
        setItems((prev) => [created, ...prev]);
      }
      setShowForm(false);
      setEditing(null);
      if (data.date) setSelectedYear(new Date(data.date).getUTCFullYear());
    } catch (err) {
      report(err, "cashflow.actionFailed");
    } finally {
      setSaving(false);
    }
  }

  async function handleDelete(id: number) {
    if (!(await confirm(t("Deze uitgave verwijderen?")))) return;
    setDeleting(id);
    try {
      await api.cashflow.expenses.delete(id);
      setItems((prev) => prev.filter((i) => i.id !== id));
    } catch (err) {
      report(err, "cashflow.actionFailed");
    } finally {
      setDeleting(null);
    }
  }

  const filteredItems = items.filter((item) => {
    if (categoryFilter !== "all" && item.category !== categoryFilter) return false;
    if (tradeNameFilter !== "all") {
      if (tradeNameFilter === "none" && item.tradeNameId !== null) return false;
      if (tradeNameFilter !== "none" && String(item.tradeNameId) !== tradeNameFilter) return false;
    }
    if (searchQuery.trim()) {
      const q = searchQuery.toLowerCase();
      const matchDesc = item.description.toLowerCase().includes(q);
      const matchNotes = item.notes?.toLowerCase().includes(q);
      const matchCat = item.category?.toLowerCase().includes(q);
      if (!matchDesc && !matchNotes && !matchCat) return false;
    }
    return true;
  });

  const totalFilteredAmount = filteredItems.reduce((s, i) => s + (i.amount || 0), 0);
  const categoriesList = Array.from(new Set(items.map((i) => i.category || DEFAULT_EXPENSE_CATEGORY)));

  return (
    <ActionErrorScope state={actionError} className="px-4 sm:px-6 py-6 max-w-4xl mx-auto space-y-6">
      {dialog}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-xl font-bold text-white flex items-center gap-2">
            <Receipt className="size-5 text-blue-400" />
            {t("Uitgaven")}
          </h1>
          <p className="text-xs text-zinc-400 mt-0.5">
            {filteredItems.length} {filteredItems.length === 1 ? t("uitgave") : t("uitgaven")} {t("in")} {selectedYear}
          </p>
        </div>
        <div className="flex items-center gap-3">
          <YearSelector year={selectedYear} onChange={setSelectedYear} />
          {!showForm && !editing && (
            <Button
              onClick={() => setShowForm(true)}
              className="bg-blue-600 hover:bg-blue-700 text-white text-xs px-3 py-1.5"
            >
              <Plus className="size-3.5 mr-1" />
              {t("Nieuwe uitgave")}
            </Button>
          )}
        </div>
      </div>

      <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
        <div className="p-4 bg-zinc-900 border border-zinc-800 rounded-xl space-y-1">
          <div className="flex items-center justify-between text-xs text-zinc-400">
            <span>{t("Totale uitgaven")}</span>
            <Receipt className="size-4 text-rose-400" />
          </div>
          <p className="text-xl font-bold text-white">{formatEuro(totalFilteredAmount)}</p>
          <p className="text-[11px] text-zinc-500">
            {selectedYear} • {t(filteredItems.length === 1 ? "cashflow.expenseCountOne" : "cashflow.expenseCount", { count: String(filteredItems.length) })}
          </p>
        </div>

        <div className="p-4 bg-zinc-900 border border-zinc-800 rounded-xl space-y-1">
          <div className="flex items-center justify-between text-xs text-zinc-400">
            <span>{t("Categorieën")}</span>
            <Tag className="size-4 text-blue-400" />
          </div>
          <p className="text-xl font-bold text-white">{categoriesList.length}</p>
          <p className="text-[11px] text-zinc-500">{t("Actieve kostenposten")}</p>
        </div>

        <div className="p-4 bg-zinc-900 border border-zinc-800 rounded-xl space-y-1">
          <div className="flex items-center justify-between text-xs text-zinc-400">
            <span>{t("Gemiddeld per uitgave")}</span>
            <Calendar className="size-4 text-emerald-400" />
          </div>
          <p className="text-xl font-bold text-white">
            {formatEuro(filteredItems.length > 0 ? totalFilteredAmount / filteredItems.length : 0)}
          </p>
          <p className="text-[11px] text-zinc-500">{t("In geselecteerde selectie")}</p>
        </div>
      </div>

      {showForm && !editing && (
        <ExpenseForm
          tradeNames={tradeNames}
          onSave={handleSave}
          onCancel={() => setShowForm(false)}
          loading={saving}
        />
      )}

      <div className="flex flex-col sm:flex-row gap-2.5 items-stretch sm:items-center justify-between bg-zinc-900/50 p-3 rounded-xl border border-zinc-800/80">
        <div className="relative flex-1">
          <Search className="size-3.5 absolute left-3 top-1/2 -translate-y-1/2 text-zinc-400" />
          <Input
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            aria-label={t("Zoek in uitgaven...")}
            placeholder={t("Zoek in uitgaven...")}
            className="pl-8 bg-zinc-850 border-zinc-750 text-xs h-11 sm:h-8"
          />
        </div>
        <div className="flex min-w-0 items-center gap-2 flex-wrap">
          <select
            value={categoryFilter}
            onChange={(e) => setCategoryFilter(e.target.value)}
            aria-label={t("Categorie")}
            className="max-w-full sm:max-w-56 rounded-lg border border-zinc-750 bg-zinc-850 px-2.5 py-1 text-xs text-zinc-300 focus:outline-none focus:ring-1 focus:ring-blue-500 h-11 sm:h-8"
          >
            <option value="all">{t("Alle categorieën")}</option>
            {categoriesList.map((cat) => (
              <option key={cat} value={cat}>
                {cat}
              </option>
            ))}
          </select>

          {tradeNames.length > 0 && (
            <select
              value={tradeNameFilter}
              onChange={(e) => setTradeNameFilter(e.target.value)}
              aria-label={t("Handelsnaam")}
              className="max-w-full sm:max-w-56 rounded-lg border border-zinc-750 bg-zinc-850 px-2.5 py-1 text-xs text-zinc-300 focus:outline-none focus:ring-1 focus:ring-blue-500 h-11 sm:h-8"
            >
              <option value="all">{t("Alle handelsnamen")}</option>
              <option value="none">{t("Geen handelsnaam")}</option>
              {tradeNames.map((tn) => (
                <option key={tn.id} value={String(tn.id)}>
                  {tn.displayName}
                </option>
              ))}
            </select>
          )}
        </div>
      </div>

      {loading ? (
        <div className="flex justify-center py-12">
          <div className="size-6 rounded-full border-2 border-blue-500 border-t-transparent animate-spin" />
        </div>
      ) : filteredItems.length === 0 && !showForm ? (
        <div className="text-center py-16 text-zinc-500 bg-zinc-900/30 border border-zinc-800/60 rounded-xl">
          <Receipt className="size-8 mx-auto mb-3 opacity-30" />
          <p className="text-sm">{t("Geen uitgaven gevonden.")}</p>
          <button
            onClick={() => setShowForm(true)}
            className="max-sm:min-h-11 mt-3 text-xs text-blue-400 hover:text-blue-300 cursor-pointer"
          >
            {t("Voeg je eerste uitgave toe")}
          </button>
        </div>
      ) : (
        <div className="space-y-3">
          {filteredItems.map((item) => (
            <div key={item.id}>
              {editing?.id === item.id ? (
                <ExpenseForm
                  initial={editing}
                  tradeNames={tradeNames}
                  onSave={handleSave}
                  onCancel={() => setEditing(null)}
                  loading={saving}
                />
              ) : (
                <div className="flex items-center justify-between p-4 bg-zinc-900 border border-zinc-800 rounded-xl hover:border-zinc-700 transition-colors gap-4">
                  <div className="space-y-1.5 min-w-0 flex-1">
                    <div className="flex items-center gap-2 flex-wrap wrap-anywhere">
                      <p className="font-semibold text-white truncate">{item.description}</p>
                      {item.category && (
                        <span className="inline-flex items-center px-2 py-0.5 rounded-full bg-zinc-800 border border-zinc-700 text-[11px] text-zinc-300">
                          {item.category}
                        </span>
                      )}
                      {item.tradeNameDisplay && (
                        <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-blue-500/10 border border-blue-500/20 text-[11px] text-blue-400">
                          <Building2 className="size-3" />
                          {item.tradeNameDisplay}
                        </span>
                      )}
                    </div>

                    <div className="flex flex-wrap items-center gap-3 text-xs text-zinc-400">
                      <span className="flex items-center gap-1">
                        <Calendar className="size-3 text-zinc-500" />
                        {formatDate(item.date, "short", "-")}
                      </span>
                      {item.notes && (
                        <span className="text-zinc-500 truncate max-w-xs">• {item.notes}</span>
                      )}
                    </div>
                  </div>

                  <div className="flex items-center gap-3 shrink-0">
                    <span className="text-sm font-bold text-white tracking-tight">
                      {formatEuro(item.amount)}
                    </span>

                    {item.receiptPdfPath && (
                      <button
                        onClick={() => setViewingReceiptExpense(item)}
                        className="inline-flex min-h-11 min-w-11 sm:min-h-8 sm:min-w-0 items-center justify-center gap-1 px-2 rounded-lg bg-blue-500/10 hover:bg-blue-500/20 text-blue-400 border border-blue-500/20 text-xs font-medium transition-colors cursor-pointer"
                        aria-label={`${t("Bon bekijken")}: ${item.description}`}
                        title={t("Bon bekijken")}
                      >
                        <FileText className="size-3.5" />
                        <span className="hidden sm:inline">{t("Bon")}</span>
                      </button>
                    )}

                    <div className="flex items-center">
                      <IconAction icon={Pencil} label={t("Bewerken")} subject={item.description} onClick={() => setEditing(item)} />
                      <IconAction icon={Trash2} label={t("Verwijderen")} subject={item.description} tone="danger" onClick={() => handleDelete(item.id)} disabled={deleting === item.id} />
                    </div>
                  </div>
                </div>
              )}
            </div>
          ))}
        </div>
      )}

      {viewingReceiptExpense?.receiptPdfPath && (
        <DocumentModal
          title={`${viewingReceiptExpense.description} — ${t("Bon / Factuur")}`}
          path={viewingReceiptExpense.receiptPdfPath}
          fileName={viewingReceiptExpense.receiptPdfName || t("Bon.pdf")}
          onClose={() => setViewingReceiptExpense(null)}
        />
      )}
    </ActionErrorScope>
  );
}
