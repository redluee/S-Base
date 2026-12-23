import { describe, expect, it } from "bun:test";
import { ApiError } from "@/lib/api/core";
import { classifyError, enqueueOp, type QueuedOp } from "./ops";

const put = (entity: QueuedOp["entity"], id: string, body: object): QueuedOp =>
  ({ entity, id, kind: "put", body }) as QueuedOp;

describe("enqueueOp", () => {
  it("coalesces puts for the same row, later fields win", () => {
    const queue = enqueueOp([put("items", "a", { listId: "L", title: "x", position: 1 })], put("items", "a", { title: "y" }));
    expect(queue).toEqual([put("items", "a", { listId: "L", title: "y", position: 1 })]);
  });

  it("keeps different rows apart", () => {
    expect(enqueueOp([put("items", "a", { title: "x" })], put("items", "b", { title: "y" }))).toHaveLength(2);
  });

  it("does not merge across a delete or restore of the same row", () => {
    const queue: QueuedOp[] = [put("items", "a", { title: "x" }), { entity: "items", id: "a", kind: "delete", body: null }];
    expect(enqueueOp(queue, put("items", "a", { title: "z" }))).toHaveLength(3);
  });

  it("does not merge when the new body points at a row created in between", () => {
    const queue = [put("items", "a", { listId: "L", title: "x" }), put("groups", "g", { listId: "L", name: "G" })];
    const next = enqueueOp(queue, put("items", "a", { groupId: "g" }));
    expect(next).toHaveLength(3);
    expect(next[2]).toEqual(put("items", "a", { groupId: "g" }));
  });

  it("merges when the in-between ops are unrelated", () => {
    const queue = [put("items", "a", { listId: "L", title: "x" }), put("items", "b", { listId: "L", title: "b" })];
    const next = enqueueOp(queue, put("items", "a", { note: "n" }));
    expect(next).toHaveLength(2);
    expect(next[0]).toEqual(put("items", "a", { listId: "L", title: "x", note: "n" }));
  });

  it("never merges checks", () => {
    const check: QueuedOp = { entity: "runs", id: "r", kind: "check", body: { itemId: "i", day: "", checked: true } };
    expect(enqueueOp([check], check)).toHaveLength(2);
  });
});

describe("classifyError", () => {
  it("maps statuses", () => {
    expect(classifyError(new TypeError("fetch failed"))).toBe("transient");
    expect(classifyError(new ApiError("x", 503))).toBe("transient");
    expect(classifyError(new ApiError("x", 429))).toBe("transient");
    expect(classifyError(new ApiError("x", 401))).toBe("unauthorized");
    expect(classifyError(new ApiError("lists.itemNotFound", 404))).toBe("permanent");
    expect(classifyError(new ApiError("lists.runOpen", 409))).toBe("permanent");
  });
});
