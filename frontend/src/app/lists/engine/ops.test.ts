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

  it("keeps the order when the server clears a sibling: choosing A, B and A again ends with A", () => {
    const choose = (id: string) => put("options", id, { verdict: "chosen" });
    const queue = ["a", "b", "a"].reduce<QueuedOp[]>((ops, id) => enqueueOp(ops, choose(id)), []);
    expect(queue.map((op) => op.id)).toEqual(["a", "b", "a"]);
  });

  it("never merges checks", () => {
    const check: QueuedOp = { entity: "runs", id: "r", kind: "check", body: { itemId: "i", day: "", checked: true } };
    expect(enqueueOp([check], check)).toHaveLength(2);
  });

  it("does not merge reopening and finishing a run: the server makes a new snapshot in between", () => {
    const reopened = enqueueOp([], put("runs", "r", { finished: false }));
    expect(enqueueOp(reopened, put("runs", "r", { finished: true }))).toHaveLength(2);
    expect(enqueueOp(reopened, put("runs", "r", { note: "x" }))).toHaveLength(1);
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
