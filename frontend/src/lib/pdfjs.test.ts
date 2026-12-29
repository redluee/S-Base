import { expect, test } from "bun:test";
import { PdfFiles } from "./pdfjs";

test("a file that is not included is an error, not a request for something else", async () => {
  await expect(new PdfFiles().fetch({ filename: "other.bin" })).rejects.toThrow("other.bin");
});
