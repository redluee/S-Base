import { describe, expect, it } from "bun:test";
import { buildPresentationPayload } from "./presentation-editor-utils";

describe("buildPresentationPayload", () => {
  it("keeps the notes and summary that the editor does not show", () => {
    const payload = buildPresentationPayload(
      { notes: "Say hello", summary: "Short", bullets: ["Old"], demoUrl: "https://old.example" },
      { enabled: true, layout: "auto", listStyle: "bullets", bullets: [" New ", ""], websites: [], documents: [], images: [] },
    );
    expect(payload).toMatchObject({ notes: "Say hello", summary: "Short", bullets: ["New"] });
    expect(payload.demoUrl).toBeUndefined();
  });
});
