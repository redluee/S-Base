import { expect, test } from "bun:test";
import { projectOwing } from "./project-owing";

const row = (totalOverdue: number, totalOpen: number) => {
  const { value, note, noteTone } = projectOwing({ totalOverdue, totalOpen });
  return [value?.replace(/\s/g, " "), note, noteTone];
};

test("the row of a project says what is late, else what is open, else nothing", () => {
  expect(row(540, 1800)).toEqual(["€ 540,00", "Te laat", "danger"]);
  expect(row(540, 540)).toEqual(["€ 540,00", "Te laat", "danger"]);
  expect(row(0, 1800)).toEqual(["€ 1.800,00", "Openstaand", undefined]);
  expect(row(0, 0)).toEqual([undefined, undefined, undefined]);
});

test("a credit invoice is not owed", () => {
  expect(row(-50, -50)).toEqual([undefined, undefined, undefined]);
});
