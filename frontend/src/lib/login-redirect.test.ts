import { describe, expect, test } from "bun:test";
import { loginPath, postLoginTarget, safeNext } from "./login-redirect";

describe("safeNext", () => {
  test("accepts relative paths with a query", () => {
    expect(safeNext("/notes/capture?text=hi&url=https%3A%2F%2Fa.nl")).toBe("/notes/capture?text=hi&url=https%3A%2F%2Fa.nl");
  });
  test("rejects external, protocol-relative and malformed targets", () => {
    for (const bad of ["https://evil.nl", "//evil.nl", "/\\evil.nl", "evil", "/a\nb", "", null, undefined, "/", "/?next=/x"])
      expect(safeNext(bad)).toBeNull();
  });
  test("uses the first of repeated params", () => {
    expect(safeNext(["/notes", "/x"])).toBe("/notes");
  });
});

describe("loginPath and postLoginTarget", () => {
  test("round trips the original path and query", () => {
    const original = "/notes/capture?text=a%20b&url=https%3A%2F%2Fa.nl";
    const login = loginPath(original);
    expect(login.startsWith("/?next=")).toBe(true);
    expect(postLoginTarget(new URL(login, "http://x").searchParams.get("next"))).toBe(original);
  });
  test("falls back to the login page and dashboard", () => {
    expect(loginPath("//evil.nl")).toBe("/");
    expect(postLoginTarget("https://evil.nl")).toBe("/dashboard");
  });
});
