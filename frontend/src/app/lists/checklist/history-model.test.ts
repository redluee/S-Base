import { expect, test } from "bun:test";
import { formatRunDate, runAsText, snapshotScore } from "./history-model";

const snapshot = [
  { name: null, items: [{ title: "Sleutels", checked: true }] },
  { name: "Keuken", items: [{ title: "Afwas", checked: false }, { title: "Vloer", checked: true }] },
];

test("snapshotScore counts checked items over all groups", () => {
  expect(snapshotScore(snapshot)).toEqual({ done: 2, total: 3 });
  expect(snapshotScore(null)).toEqual({ done: 0, total: 0 });
});

test("formatRunDate uses the Amsterdam day and survives bad input", () => {
  expect(formatRunDate("2026-03-02T23:30:00.000Z")).toContain("3 mrt");
  expect(formatRunDate(null)).toBe("");
  expect(formatRunDate("nope")).toBe("");
});

test("runAsText lists groups, ticks and the note", () => {
  const text = runAsText(
    { title: "Familie Voorbeeld", note: "Sleutel terug", finishedAt: "2026-03-02T12:00:00.000Z", snapshot },
    { untitled: "Zonder titel", score: (d, t) => `${d} van ${t}`, notes: "Notities" },
  );
  expect(text.split("\n")).toEqual([
    "Familie Voorbeeld (ma 2 mrt 2026)",
    "2 van 3",
    "",
    "[x] Sleutels",
    "",
    "Keuken",
    "[ ] Afwas",
    "[x] Vloer",
    "",
    "Notities",
    "Sleutel terug",
  ]);
});
