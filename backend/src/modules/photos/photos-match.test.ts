import { describe, expect, it } from "bun:test";
import { decideCluster, decideFace, overlap, topMean } from "./photos-match";
import { VectorSet } from "./photos-vectors";

const score = (personId: string, value: number) => ({ personId, score: value });

describe("face decisions", () => {
  it("assigns only a clear and strong match", () => {
    expect(decideFace([score("a", 0.62), score("b", 0.2)], 0.9)).toMatchObject({ type: "auto", personId: "a" });
    expect(decideFace([score("a", 0.62), score("b", 0.58)], 0.9)).toMatchObject({ type: "review", personId: "a" });
    expect(decideFace([score("a", 0.42)], 0.9)).toMatchObject({ type: "auto" });
    expect(decideFace([score("a", 0.42), score("b", 0.36)], 0.9)).toMatchObject({ type: "review" });
    expect(decideFace([score("a", 0.38)], 0.9)).toMatchObject({ type: "review" });
    expect(decideFace([score("a", 0.31)], 0.9)).toEqual({ type: "none" });
    expect(decideFace([], 0.9)).toEqual({ type: "none" });
  });

  it("is stricter with poor faces", () => {
    expect(decideFace([score("a", 0.52)], 0.3)).toMatchObject({ type: "auto" });
    expect(decideFace([score("a", 0.45)], 0.3)).toMatchObject({ type: "review" });
    expect(decideFace([score("a", 0.35)], 0.3)).toEqual({ type: "none" });
  });

  it("does not join a cluster when two are about as close", () => {
    expect(decideCluster([score("a", 0.7), score("b", 0.68)], 0.9)).toBeNull();
    expect(decideCluster([score("a", 0.7), score("b", 0.3)], 0.9)).toBe("a");
    expect(decideCluster([score("a", 0.5)], 0.9)).toBeNull();
  });

  it("averages only the closest references", () => {
    expect(topMean([0.9, 0.8, 0.1], 2)).toBeCloseTo(0.85);
  });

  it("measures box overlap", () => {
    const box = { x: 0.1, y: 0.1, w: 0.2, h: 0.2 };
    expect(overlap(box, box)).toBeCloseTo(1);
    expect(overlap(box, { ...box, x: 0.6 })).toBe(0);
  });
});

describe("vector set", () => {
  it("keeps the other vectors intact when one is removed", () => {
    const set = new VectorSet();
    for (let i = 0; i < 100; i++) set.set(`v${i}`, new Float32Array([i, 1]));
    set.delete("v0");
    set.set("v99", new Float32Array([7, 7]));
    expect(set.size).toBe(99);
    expect([...(set.get("v99") ?? [])]).toEqual([7, 7]);
    expect([...(set.get("v50") ?? [])]).toEqual([50, 1]);
    expect(set.get("v0")).toBeNull();
  });
});
