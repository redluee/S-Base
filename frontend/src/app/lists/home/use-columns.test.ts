import { describe, expect, it } from "bun:test";
import { columnsFor, distribute } from "./use-columns";

describe("wall layout", () => {
  it("picks two to four columns", () => {
    expect([360, 700, 1100, 1440].map(columnsFor)).toEqual([2, 3, 4, 4]);
  });

  it("keeps reading order row by row", () => {
    expect(distribute([1, 2, 3, 4, 5], 2)).toEqual([[1, 3, 5], [2, 4]]);
  });
});
