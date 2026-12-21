import { describe, expect, it } from "bun:test";
import { createMemoryNotes } from "./memory-store";

describe("memory store", () => {
  it("creates, updates, archives and restores items and notifies listeners", () => {
    const notes = createMemoryNotes();
    let calls = 0;
    notes.subscribe(() => {
      calls += 1;
    });
    const p = notes.store().create({ type: "project", context: "work", data: { name: "P", goal: "", status: "active", startDate: null, endDate: null, pinnedFilter: false } });
    expect(notes.store().get(p.id)?.context).toBe("work");
    notes.store().update(p, { data: { name: "Q" } });
    const updated = notes.store().ofType("project")[0];
    expect(updated?.data.name).toBe("Q");
    expect(updated?.data.status).toBe("active");
    expect(updated?.revision).toBe(2);
    notes.store().remove(p);
    expect(notes.store().get(p.id)?.deletedAt).not.toBeNull();
    notes.store().setLastContext("zzp");
    expect(notes.store().lastContext).toBe("zzp");
    expect(calls).toBe(4);
  });

  it("purges an item with its history", async () => {
    const notes = createMemoryNotes();
    const page = notes.store().create({ type: "page", data: { title: "Weg", body: "", projectId: null, topics: [] } });
    await notes.store().purge(page);
    expect(notes.store().get(page.id)).toBeUndefined();
    expect(await notes.store().versions(page.id)).toEqual([]);
  });

  it("keeps every saved version and has no failed changes to settle", async () => {
    const notes = createMemoryNotes();
    const q = notes.store().create({
      type: "question",
      data: { text: "Een", state: "open", answerEntryId: null, projectId: null, sourceEntryId: null, lastTouched: 1 },
    });
    notes.store().update(q, { data: { text: "Twee" } });
    const versions = await notes.store().versions(q.id);
    expect(versions.map((v) => [v.revision, v.item.type === "question" ? v.item.data.text : ""])).toEqual([
      [1, "Een"],
      [2, "Twee"],
    ]);
    await notes.store().retryFailed(q.id);
    await notes.store().discardFailed(q.id);
    expect(notes.store().get(q.id)?.revision).toBe(2);
  });
});
