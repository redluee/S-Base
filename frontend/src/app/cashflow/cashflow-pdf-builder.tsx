import { sumAmounts, vatGroups } from "@backend/shared/cashflow";
import { Fragment } from "react";
import type { CashflowInvoiceFull } from "@/lib/api";
import { t } from "@/lib/lang";
import { amountText, formatDate, formatEuro, formatPrice } from "./cashflow-format";
import { PDF_STYLES as styles } from "./cashflow-pdf-styles";
import { formatServicePeriod, getServicePeriod } from "./cashflow-service-period";
import { describeLine, lineTitle, vatName } from "./invoices/invoice-utils";

type Line = CashflowInvoiceFull["lines"][number];

const UNITS = { hours: "uur", travel_costs: "km", service: "", discount: "" };

/** A description this long may be spread over two pages; any other line stays in one piece. */
const LONG_DESCRIPTION = 600;
const staysWhole = (line: Line) => line.taskDescription.length < LONG_DESCRIPTION;

/** Dutch words are not broken by English rules. Only what would not fit in its column by itself is cut. */
const WIDEST_WORD = 30;
const wholeWords = (word: string | null) => word?.match(new RegExp(`.{1,${WIDEST_WORD}}`, "gu")) ?? [];

function quantityText(line: Line): string {
  const unit = UNITS[line.type];
  return `${amountText(line.quantity, "quantity")}${unit && ` ${t(unit)}`}`;
}

const labelled = (label: string, value: string | null) => (value ? `${t(label)}: ${value}` : null);

function totalLabel({ status, total }: CashflowInvoiceFull): string {
  if (status === "paid") return t("cashflow.pdf.totalPaid");
  return t(total < 0 ? "cashflow.pdf.totalRefund" : "cashflow.pdf.totalDue");
}

function factsOf(invoice: CashflowInvoiceFull): [string, string][] {
  const period = getServicePeriod(invoice);
  const isPaid = invoice.status === "paid" && invoice.datePaid;
  const facts: [string, string | null][] = [
    ["Factuurdatum", formatDate(invoice.dateCreated, "long", "")],
    [
      period?.start === period?.end ? "Datum van dienstverlening" : "Periode van dienstverlening",
      period && formatServicePeriod(period),
    ],
    ["cashflow.pdf.paidOn", isPaid ? formatDate(invoice.datePaid, "long", "") : null],
    ["cashflow.dueDate", !isPaid && invoice.total > 0 ? formatDate(invoice.paymentDueDate, "long", "") : null],
  ];
  return facts.flatMap(([label, value]) => (value ? [[t(label), value]] : []));
}

/**
 * Loads the PDF library the first time it is needed; it can not run on the server.
 * However many lines there are, the column titles come back on every page, a line is never cut in two,
 * and the total stands on the same page as the last line, the dates and the note about the KOR.
 */
export async function buildInvoicePDFBlob(invoice: CashflowInvoiceFull): Promise<Blob> {
  const { pdf, Document, Page, Text, View } = await import("@react-pdf/renderer");
  const { lines, total, vatTotal, invoiceNumber } = invoice;
  const vat = vatGroups(lines);
  const net = sumAmounts([total, -vatTotal]);
  const vatText = ({ type, vatRate }: Line) => (type === "discount" ? "" : vatRate === null ? "–" : `${vatRate}%`);
  const discounts = lines.filter((line) => line.type === "discount");
  const discount = sumAmounts(discounts.map((line) => line.totalCost));
  const lastLine = lines.at(-1);
  const closingLine = lastLine && staysWhole(lastLine) ? lastLine : undefined;

  const partyOf = (title: string, texts: (string | null)[]) => (
    <View style={styles.party}>
      <Text style={styles.partyTitle}>{t(title)}</Text>
      {texts.map((text) =>
        text ? (
          <Text key={text} style={styles.partyText} hyphenationCallback={wholeWords}>
            {text}
          </Text>
        ) : null,
      )}
    </View>
  );

  const rowOf = (line: Line) => (
    <View key={line.id} style={styles.tableRow} wrap={!staysWhole(line)}>
      <View style={styles.colDescription}>
        <Text style={styles.cell} hyphenationCallback={wholeWords}>
          {lineTitle(line)}
        </Text>
        {line.date ? <Text style={styles.cellNote}>{formatDate(line.date, "long", "")}</Text> : null}
        {line.type === "travel_costs" && line.taskDescription.trim() ? (
          <Text style={styles.cellNote}>{t("Reiskosten")}</Text>
        ) : null}
        {line.type === "discount" ? <Text style={[styles.cellNote, styles.discountNote]}>{describeLine(line)}</Text> : null}
      </View>
      <Text style={[styles.cell, styles.colQuantity]}>{line.type === "discount" ? "" : quantityText(line)}</Text>
      <Text style={[styles.cell, styles.colPrice]}>{line.type === "discount" ? "" : formatPrice(line.unitPrice)}</Text>
      {vat.length > 0 ? <Text style={[styles.cell, styles.colVat]}>{vatText(line)}</Text> : null}
      <Text style={[styles.cell, styles.colAmount, styles.cellAmount]}>{formatEuro(line.totalCost)}</Text>
    </View>
  );

  const totalRow = (label: string, amount: number) => (
    <View style={styles.totalsRow}>
      <Text style={styles.totalsLabel}>{label}</Text>
      <Text style={styles.totalsValue}>{formatEuro(amount)}</Text>
    </View>
  );

  return pdf(
    <Document title={t("cashflow.invoiceTitle", { number: invoiceNumber })} author={invoice.tradeNameDisplay ?? undefined} language="nl">
      <Page size="A4" style={styles.page}>
        <View style={styles.header}>
          <View style={styles.sender}>
            {invoice.tradeNameDisplay ? (
              <Text style={styles.tradeName} hyphenationCallback={wholeWords}>
                {invoice.tradeNameDisplay}
              </Text>
            ) : null}
            {invoice.tradeNameAddress ? (
              <Text style={styles.tradeSub} hyphenationCallback={wholeWords}>
                {invoice.tradeNameAddress}
              </Text>
            ) : null}
          </View>
          <View style={styles.invoiceLabel}>
            <Text style={styles.docType}>{t("cashflow.pdf.title")}</Text>
            <Text style={styles.reference}>
              {t("Factuurnummer")} <Text style={styles.referenceValue}>{invoiceNumber}</Text>
            </Text>
          </View>
        </View>

        <View style={styles.parties}>
          {partyOf("cashflow.pdf.billedTo", [
            invoice.clientName,
            invoice.clientAddress,
            invoice.clientEmail,
            labelled("cashflow.pdf.kvk", invoice.clientKvk),
          ])}
          {invoice.tradeNameDisplay
            ? partyOf("cashflow.pdf.from", [
                invoice.tradeNameDisplay,
                labelled("cashflow.pdf.kvk", invoice.tradeNameKvk),
                labelled("IBAN", invoice.tradeNameIban),
                labelled("cashflow.pdf.vat", invoice.tradeNameVat),
              ])
            : null}
        </View>

        <View style={styles.table}>
          <View style={styles.tableHeader} fixed>
            <Text style={[styles.columnTitle, styles.colDescription]}>{t("Omschrijving")}</Text>
            <Text style={[styles.columnTitle, styles.colQuantity]}>{t("Aantal")}</Text>
            <Text style={[styles.columnTitle, styles.colPrice]}>{t("cashflow.unitPrice")}</Text>
            {vat.length > 0 ? <Text style={[styles.columnTitle, styles.colVat]}>{t("cashflow.vat")}</Text> : null}
            <Text style={[styles.columnTitle, styles.colAmount]}>{t("cashflow.amount")}</Text>
          </View>
          {lines.filter((line) => line !== closingLine).map(rowOf)}

          <View wrap={false} style={styles.table}>
            {closingLine ? rowOf(closingLine) : null}
            <View style={styles.totals}>
              {discounts.length > 0 ? (
                <>
                  {totalRow(t("cashflow.pdf.subtotal"), sumAmounts([net, -discount]))}
                  {totalRow(t("Korting"), discount)}
                </>
              ) : null}
              {vat.length > 0 ? totalRow(t("cashflow.pdf.netTotal"), net) : null}
              {vat.map((group) => (
                <Fragment key={group.rate}>
                  {totalRow(t("cashflow.vatOver", { vat: vatName(group.rate), amount: formatEuro(group.net) }), group.vat)}
                </Fragment>
              ))}
              <View style={styles.grandTotalRow}>
                <Text style={styles.grandTotalLabel}>{totalLabel(invoice)}</Text>
                <Text style={styles.grandTotalValue}>{formatEuro(total)}</Text>
              </View>
            </View>
            <View style={styles.facts}>
              {factsOf(invoice).map(([label, value]) => (
                <View key={label} style={styles.fact}>
                  <Text style={styles.factLabel}>{label}</Text>
                  <Text style={styles.factValue}>{value}</Text>
                </View>
              ))}
            </View>
            {invoice.isKor ? (
              <View style={styles.note}>
                <Text style={styles.noteText} hyphenationCallback={wholeWords}>
                  {t("cashflow.pdf.korNote")}
                </Text>
              </View>
            ) : null}
          </View>
        </View>

        <View style={styles.footer} fixed>
          <Text style={styles.footerText}>{t("cashflow.pdf.thanks")}</Text>
          <Text
            style={styles.footerText}
            render={({ pageNumber, totalPages }) =>
              t("cashflow.pdf.pageOf", { number: invoiceNumber, page: String(pageNumber), pages: String(totalPages) })
            }
          />
        </View>
      </Page>
    </Document>,
  ).toBlob();
}
