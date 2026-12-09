import type {
  FinanceData,
  FinanceImportSelection,
  FinanceImportSource,
  FinanceAccountType,
  FinanceImportFormat,
} from "@backend/types/finance";
import { FINANCE_IMPORT_MAX_BYTES } from "@backend/shared/finance";

export function detectImportFormat(content: string): FinanceImportFormat {
  return content.replace(/^\uFEFF/, "").trimStart().startsWith("<") ? "camt053" : "ing-csv";
}

export async function readImportFile(file: File): Promise<string> {
  if (!/\.(csv|xml)$/i.test(file.name)) throw new Error("finance.import.fileType");
  if (file.size > FINANCE_IMPORT_MAX_BYTES) throw new Error("finance.import.size");
  const bytes = await file.arrayBuffer();
  try {
    return new TextDecoder("utf-8", { fatal: true }).decode(bytes);
  } catch {
    const content = new TextDecoder("windows-1252").decode(bytes);
    if (detectImportFormat(content) === "camt053") throw new Error("finance.import.xml");
    return content;
  }
}

export interface ImportChoice {
  target: string;
  name: string;
  type: FinanceAccountType;
  extendOpening: boolean;
  dates: string[];
}
export function importRows(
  source: FinanceImportSource,
  data: FinanceData,
  target: string,
) {
  return source.balances.map((balance) => {
    const existing = data.observations.find(
      (observation) =>
        observation.accountId === Number(target) &&
        observation.date === balance.date,
    );
    const expectedCents = existing?.balanceCents ?? null;
    return {
      ...balance,
      expectedCents,
      state:
        expectedCents === balance.balanceCents
          ? ("same" as const)
          : expectedCents === null
            ? ("new" as const)
            : ("conflict" as const),
    };
  });
}
export function defaultImportChoice(
  source: FinanceImportSource,
  data: FinanceData,
  target = "",
): ImportChoice {
  return {
    target,
    name: source.suggestedName ?? "",
    type: source.suggestedType ?? "current",
    extendOpening: false,
    dates: importRows(source, data, target)
      .filter((row) => row.state !== "conflict")
      .map((row) => row.date),
  };
}
export function importSelections(
  sources: FinanceImportSource[],
  choices: Record<string, ImportChoice>,
  data: FinanceData,
): FinanceImportSelection[] {
  return sources.flatMap((source) => {
    const choice = choices[source.sourceKey];
    if (!choice?.target || !choice.dates.length) return [];
    return [
      {
        sourceKey: source.sourceKey,
        ...(choice.target === "new"
          ? { newAccount: { name: choice.name, type: choice.type } }
          : { accountId: Number(choice.target) }),
        extendOpening: choice.extendOpening,
        entries: importRows(source, data, choice.target)
          .filter((row) => choice.dates.includes(row.date))
          .map((row) => ({ date: row.date, expectedCents: row.expectedCents })),
      },
    ];
  });
}

/** Initial per-source choices: matched account, else "new" when there are no accounts yet, else skipped. */
export function initialImportChoices(
  sources: FinanceImportSource[],
  data: FinanceData,
  defaultName: (source: FinanceImportSource) => string,
): Record<string, ImportChoice> {
  return Object.fromEntries(
    sources.map((source) => {
      const target = source.matchedAccountId ? String(source.matchedAccountId) : data.accounts.length ? "" : "new";
      return [source.sourceKey, { ...defaultImportChoice(source, data, target), name: source.suggestedName ?? defaultName(source) }];
    }),
  );
}

export interface ImportReview {
  selections: FinanceImportSelection[];
  /** Number of day balances that will be written. */
  selectedCount: number;
  /** A selected balance predates an existing account's opening date without consent to move it. */
  missingConsent: boolean;
  /** Two sources point at the same existing account. */
  duplicates: boolean;
  /** Sources that need an anchor balance or are not mapped to an account. */
  skipped: number;
}

export function reviewImport(
  sources: FinanceImportSource[],
  choices: Record<string, ImportChoice>,
  data: FinanceData,
): ImportReview {
  const selections = importSelections(sources, choices, data);
  const selectedCount = selections.reduce((sum, selection) => sum + selection.entries.length, 0);
  const missingConsent = selections.some((selection) => {
    const account = data.accounts.find((entry) => entry.id === selection.accountId);
    return !!account && !selection.extendOpening && selection.entries.some((entry) => entry.date < account.openingDate);
  });
  const targets = selections.flatMap((selection) => (selection.accountId === undefined ? [] : [selection.accountId]));
  const duplicates = new Set(targets).size !== targets.length;
  const skipped = sources.filter((source) => source.needsBalance || !choices[source.sourceKey]?.target).length;
  return { selections, selectedCount, missingConsent, duplicates, skipped };
}

export interface RequestGate {
  /** Starts a request and returns its token; earlier tokens become stale. */
  next(): number;
  /** True while `token` belongs to the latest request (not superseded or cancelled). */
  current(token: number): boolean;
  /** Makes every running request stale. */
  cancel(): void;
}

/** Stale-response guard: only the latest started request may apply its result. */
export function createRequestGate(): RequestGate {
  let latest = 0;
  return {
    next: () => ++latest,
    current: (token) => token === latest,
    cancel: () => {
      latest += 1;
    },
  };
}
