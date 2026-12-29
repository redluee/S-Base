import { describe, expect, it } from "bun:test";
import { buildPresentationPayload, hasPresentationChanges, initialEditorState } from "./presentation-editor-utils";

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

describe("hasPresentationChanges", () => {
  const saved = {
    images: [{ url: "/api/uploads/minor_a.pdf", caption: "Verslag" }, { url: "/api/uploads/minor_b.png" }],
    websites: [
      { title: "A", url: "https://example.com" },
      { title: "B", url: "https://example.com" },
    ],
  };

  it("opens without changes, also for older data that the editor tidies up", () => {
    for (const data of [{}, saved, { demoUrl: "https://example.com" }, { links: [{ title: "", url: "https://example.com" }] }]) {
      expect(hasPresentationChanges(data, initialEditorState(data))).toBe(false);
    }
  });

  it("notices every kind of edit but not an empty row", () => {
    const state = initialEditorState(saved);
    expect(hasPresentationChanges(saved, { ...state, bullets: ["", " "] })).toBe(false);
    expect(hasPresentationChanges(saved, { ...state, bullets: ["Nieuw"] })).toBe(true);
    expect(hasPresentationChanges(saved, { ...state, enabled: false })).toBe(true);
    expect(hasPresentationChanges(saved, { ...state, layout: "demo" })).toBe(true);
    expect(hasPresentationChanges(saved, { ...state, listStyle: "steps" })).toBe(true);
    expect(hasPresentationChanges(saved, { ...state, websites: [] })).toBe(true);
    expect(hasPresentationChanges(saved, { ...state, documents: [] })).toBe(true);
    expect(hasPresentationChanges(saved, { ...state, images: [] })).toBe(true);
  });
});
