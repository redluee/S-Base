import type { WineScan } from "@backend/types/recipes";

export interface ScannedFields {
  brand: string;
  type: string;
  variety: string;
  vintage: string;
  countryRegion: string;
}

export const NOTHING_SCANNED: ScannedFields = { brand: "", type: "", variety: "", vintage: "", countryRegion: "" };

export function scannedFields(scan: WineScan): ScannedFields {
  return {
    brand: scan.brand ?? "",
    type: scan.type ?? "",
    variety: scan.variety ?? "",
    vintage: scan.vintage === null ? "" : String(scan.vintage),
    countryRegion: scan.countryRegion ?? "",
  };
}

/** Only replaces a value that is empty or was filled in by the previous scan, never what the user typed. */
export function fillField(current: string, previous: string, scanned: string): string {
  return current.trim() === "" || current === previous ? scanned : current;
}
