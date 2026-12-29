import { afterEach, describe, expect, test } from "bun:test";
import { asWrite, beginPageRefresh, endPageRefresh, isPageRefreshOutdated } from "./page-refresh";

afterEach(() => void endPageRefresh());

describe("page refresh", () => {
  test("is up to date when nothing was changed meanwhile", async () => {
    await asWrite(async () => {});
    beginPageRefresh();
    expect(isPageRefreshOutdated()).toBe(false);
    expect(endPageRefresh()).toBe(false);
  });

  test("is outdated when a change was sent or answered while the page was read", async () => {
    beginPageRefresh();
    await asWrite(async () => {});
    expect(isPageRefreshOutdated()).toBe(true);
    expect(endPageRefresh()).toBe(true);
    expect(isPageRefreshOutdated()).toBe(false);
  });

  test("is outdated while a change that started earlier is still on its way, also when it fails", async () => {
    let fail = () => {};
    const change = asWrite(() => new Promise((_, reject) => (fail = () => reject(new Error("no")))));
    beginPageRefresh();
    expect(isPageRefreshOutdated()).toBe(true);
    fail();
    await expect(change).rejects.toThrow("no");
    expect(endPageRefresh()).toBe(true);
  });
});
