import { type AnyColumn, type SQL, sql } from "drizzle-orm";
import { ACCENT_PAIRS, IGNORED_SEARCH_CHARACTERS, normalizeSearchString } from "../shared/search";

export function sqlSortText(column: AnyColumn): SQL {
  return ACCENT_PAIRS.reduce<SQL>(
    (expr, [accented, plain]) => sql`replace(${expr}, ${accented}, ${plain})`,
    sql`lower(${column})`,
  );
}

export function sqlNormalize(column: AnyColumn): SQL {
  return IGNORED_SEARCH_CHARACTERS.reduce<SQL>((expr, char) => sql`replace(${expr}, ${char}, '')`, sqlSortText(column));
}

export function matchesSearch(column: AnyColumn, q: string): SQL {
  return sql`instr(${sqlNormalize(column)}, ${normalizeSearchString(q)}) > 0`;
}
