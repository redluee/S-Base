"use client";

import { type FormEvent, useRef, useState } from "react";
import { InlineAlert } from "@/components/ui/inline-alert";
import { api, ApiError, type CashflowClient, type CashflowInvoiceFull, type CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { useActionError } from "@/lib/use-action-error";
import { ClientWindow } from "../clients/client-window";
import { focusPageTitle } from "../page-header";
import { useToast } from "../toast";
import { TradeNameWindow } from "../trade-names/trade-name-window";
import { type AttentionRow, AttentionRows } from "./attention-rows";
import type { InvoiceWarning } from "./invoice-warnings";

type Place = InvoiceWarning["where"];
type Filling = { client: CashflowClient; tradeName?: undefined } | { client?: undefined; tradeName: CashflowTradeName };

const ACTIONS: Record<Place, string> = {
  invoice: "cashflow.completeInvoice",
  sender: "cashflow.completeTradeName",
  client: "cashflow.completeClient",
};

/** For who keeps the client and the trade names itself, such as the invoice form. */
export interface FilledElsewhere {
  onClientSaved?: (client: CashflowClient) => void;
  onTradeNameSaved?: (tradeName: CashflowTradeName) => void;
}

/** What was pressed is gone once the gap is filled. */
function keepFocusIn(dialog: HTMLElement | null) {
  requestAnimationFrame(() => {
    if (document.activeElement && document.activeElement !== document.body) return;
    if (dialog) dialog.focus({ preventScroll: true });
    else focusPageTitle();
  });
}

/**
 * What is still missing on an invoice before it can go to a client. With `invoice` a press leads to where it is filled
 * in; the details of the client and the sender are filled in here, and `onFilled` gets the invoice with them on it.
 */
export function MissingList({ warnings, invoice, before = [], onEdit, onFilled, onClientSaved, onTradeNameSaved }: {
  warnings: InvoiceWarning[];
  invoice?: CashflowInvoiceFull;
  /** What else needs attention, above what is missing. */
  before?: AttentionRow[];
  /** For the invoice form, which is already under this window. */
  onEdit?: () => void;
  onFilled?: (invoice: CashflowInvoiceFull) => void;
} & FilledElsewhere) {
  const block = useRef<HTMLDivElement>(null);
  const toast = useToast();
  const { error, report, clear } = useActionError();
  const [busy, setBusy] = useState(false);
  const [filling, setFilling] = useState<Filling | null>(null);

  async function attempt(action: () => Promise<void>) {
    if (busy) return;
    clear();
    setBusy(true);
    try {
      await action();
    } catch (err) {
      report(err, "cashflow.actionFailed");
    } finally {
      setBusy(false);
    }
  }

  const openClient = ({ clientId }: CashflowInvoiceFull) =>
    attempt(async () => setFilling({ client: await api.cashflow.clients.get(clientId) }));

  const openTradeName = ({ tradeNameId }: CashflowInvoiceFull) =>
    attempt(async () => {
      const tradeName = (await api.cashflow.tradeNames.list()).find(({ id }) => id === tradeNameId);
      if (!tradeName) throw new ApiError("cashflow.tradeNameNotFound", 404);
      setFilling({ tradeName });
    });

  function filled(id: number, name: string) {
    const dialog = block.current?.closest<HTMLElement>("[role=dialog]") ?? null;
    setFilling(null);
    toast(t("cashflow.toast.saved", { name }));
    void attempt(async () => {
      onFilled?.(await api.cashflow.invoices.get(id));
      keepFocusIn(dialog);
    });
  }

  function leadTo(place: Place): Partial<AttentionRow> {
    if (!invoice) return {};
    const action = t(ACTIONS[place]);
    if (place === "client") return { action, isClear: true, busy, onOpen: () => void openClient(invoice) };
    if (place === "sender") return { action, isClear: true, busy, onOpen: () => void openTradeName(invoice) };
    return onEdit ? { action, isClear: true, onOpen: onEdit } : { action, isClear: true, href: `/cashflow/invoices/new?edit=${invoice.id}` };
  }

  const places = [...new Set(warnings.map(({ where }) => where))];
  const rows = places.map((place) => ({
    key: place,
    texts: warnings.filter(({ where }) => where === place).map(({ text }) => text),
    ...leadTo(place),
  }));
  if (rows.length + before.length === 0) return null;
  return (
    <div ref={block} className="flex flex-col gap-2">
      <AttentionRows rows={[...before, ...rows]} />
      <InlineAlert>{error}</InlineAlert>
      {invoice && filling && (
        // What is typed in these windows is not typed in the mail that can be under them.
        <div className="contents" onInput={(event: FormEvent) => event.stopPropagation()}>
          {filling.client && (
            <ClientWindow
              client={filling.client}
              onClose={() => setFilling(null)}
              onSaved={(client) => {
                onClientSaved?.(client);
                filled(invoice.id, client.name);
              }}
            />
          )}
          {filling.tradeName && (
            <TradeNameWindow
              tradeName={filling.tradeName}
              onClose={() => setFilling(null)}
              onSaved={(tradeName) => {
                onTradeNameSaved?.(tradeName);
                filled(invoice.id, tradeName.displayName);
              }}
            />
          )}
        </div>
      )}
    </div>
  );
}
