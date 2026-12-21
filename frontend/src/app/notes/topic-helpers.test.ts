import { describe, expect, test } from "bun:test";
import { toggleTopic } from "./topic-helpers";

describe("toggleTopic", () => {
  test("adds and removes", () => {
    expect(toggleTopic(["a"], "b")).toEqual(["a", "b"]);
    expect(toggleTopic(["a", "b"], "a")).toEqual(["b"]);
  });
});
