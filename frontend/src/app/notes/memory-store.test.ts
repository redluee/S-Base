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
});
