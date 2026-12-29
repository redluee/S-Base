import type { Styles } from "@react-pdf/renderer";

export const ACCENT = "#008767";
const TEXT = "#2b2b2b";
const TITLE = "#111111";
const LIGHT = "#888888";
const BOLD = "Helvetica-Bold";
const SIDE = 51;
const FOOTER_BOTTOM = 34;

/** Without this a page that is too full presses its content together, text over text, instead of breaking. */
const KEEP_HEIGHT = { flexShrink: 0 } as const;
const ROW = { ...KEEP_HEIGHT, flexDirection: "row", justifyContent: "space-between" } as const;
const CELLS = { paddingVertical: 6, paddingHorizontal: 6 } as const;

/** A `lineHeight` needs a `fontSize` in the same style: it does not look at the one of the page. */
export const PDF_STYLES = {
  page: {
    fontFamily: "Helvetica",
    fontSize: 10,
    color: TEXT,
    backgroundColor: "#ffffff",
    paddingTop: 56.7,
    paddingBottom: FOOTER_BOTTOM + 46,
    paddingHorizontal: SIDE,
  },

  header: { ...ROW, alignItems: "flex-start", borderBottom: `2pt solid ${ACCENT}`, paddingBottom: 16, marginBottom: 30, gap: 20 },
  sender: { flex: 1 },
  tradeName: { ...KEEP_HEIGHT, fontSize: 24, fontFamily: BOLD, letterSpacing: 0.5, color: TITLE, marginBottom: 4 },
  tradeSub: { ...KEEP_HEIGHT, fontSize: 10, color: "#666666", lineHeight: 1.4 },
  invoiceLabel: { alignItems: "flex-end" },
  docType: { fontSize: 14, fontFamily: BOLD, color: TITLE, letterSpacing: 1, textTransform: "uppercase", marginBottom: 6 },
  reference: { fontSize: 11, color: "#444444" },
  referenceValue: { fontFamily: BOLD, color: ACCENT },

  parties: { ...ROW, marginBottom: 30, gap: 20 },
  party: { flex: 1 },
  partyTitle: { ...KEEP_HEIGHT, fontFamily: BOLD, textTransform: "uppercase", letterSpacing: 0.5, color: LIGHT, marginBottom: 8 },
  partyText: { ...KEEP_HEIGHT, fontSize: 11, lineHeight: 1.4, marginBottom: 2 },

  table: { ...KEEP_HEIGHT },
  tableHeader: { ...ROW, ...CELLS, paddingVertical: 8, borderBottom: `2pt solid ${ACCENT}` },
  tableRow: { ...ROW, ...CELLS, borderBottom: "1pt solid #eeeeee" },
  colDescription: { flex: 1, paddingRight: 8 },
  colQuantity: { width: 55, textAlign: "right" },
  colPrice: { width: 90, textAlign: "right" },
  colVat: { width: 40, textAlign: "right" },
  colAmount: { width: 80, textAlign: "right" },
  columnTitle: { fontFamily: BOLD, color: LIGHT, textTransform: "uppercase", letterSpacing: 0.5 },
  cell: { ...KEEP_HEIGHT, fontSize: 11 },
  cellAmount: { fontFamily: BOLD },
  cellNote: { ...KEEP_HEIGHT, fontSize: 9, color: "#666666", marginTop: 2 },
  discountNote: { color: ACCENT },

  totals: { ...KEEP_HEIGHT, width: 260, alignSelf: "flex-end", marginTop: 8, marginBottom: 12 },
  totalsRow: { ...ROW, ...CELLS },
  totalsLabel: { fontSize: 11, color: "#555555" },
  totalsValue: { fontSize: 11, textAlign: "right" },
  grandTotalRow: { ...ROW, ...CELLS, paddingTop: 10, borderTop: `2pt solid ${ACCENT}` },
  grandTotalLabel: { fontSize: 13, fontFamily: BOLD, color: TITLE },
  grandTotalValue: { fontSize: 13, fontFamily: BOLD, color: ACCENT, textAlign: "right" },

  facts: { ...KEEP_HEIGHT, marginBottom: 8 },
  fact: { ...ROW, borderBottom: "1pt solid #eeeeee", paddingVertical: 6 },
  factLabel: { fontSize: 11, color: LIGHT, width: "45%" },
  factValue: { fontSize: 11, fontFamily: BOLD, textAlign: "right", width: "55%" },

  note: { ...KEEP_HEIGHT, backgroundColor: "#f7f7f5", borderLeft: `3pt solid ${ACCENT}`, paddingVertical: 12, paddingHorizontal: 16 },
  noteText: { fontSize: 10, color: "#555555", lineHeight: 1.5 },

  footer: {
    position: "absolute",
    bottom: FOOTER_BOTTOM,
    left: SIDE,
    right: SIDE,
    paddingTop: 14,
    borderTop: "1pt solid #dddddd",
    flexDirection: "row",
    justifyContent: "space-between",
  },
  footerText: { fontSize: 9, color: "#767676" },
} satisfies Styles;
