import { afterAll, afterEach, describe, expect, spyOn, test } from "bun:test";
import { request, requestInBackground } from "./core";
import { beginPageRefresh, endPageRefresh } from "../page-refresh";
import { lastStartedRequest, onSaved } from "./saved-signal";

const fetchMock = spyOn(globalThis, "fetch");
const answer = (response: () => Promise<Response>) => fetchMock.mockImplementation(Object.assign(response, { preconnect: () => {} }));

describe("saved signal", () => {
  afterEach(() => void fetchMock.mockReset());
  afterAll(() => fetchMock.mockRestore());

  test("announces accepted changes, not reads or failures", async () => {
    const seen: number[] = [];
    const stop = onSaved((startedAt) => seen.push(startedAt));
    answer(async () => Response.json({}));
    await request("/x");
    expect(seen).toEqual([]);
    await request("/x", { method: "PUT" });
    expect(seen).toEqual([lastStartedRequest()]);
    answer(async () => Response.json({ error: "common.serverError" }, { status: 500 }));
    await expect(request("/x", { method: "PUT" })).rejects.toThrow();
    stop();
    answer(async () => Response.json({}));
    await request("/x", { method: "DELETE" });
    expect(seen).toHaveLength(1);
  });

  test("says nothing about work in the background", async () => {
    const seen: number[] = [];
    const stop = onSaved((startedAt) => seen.push(startedAt));
    answer(async () => Response.json({}));
    await requestInBackground("/x", { method: "PUT" });
    expect(seen).toEqual([]);
    beginPageRefresh();
    await requestInBackground("/x", { method: "PUT" });
    expect(endPageRefresh()).toBe(false);
    stop();
  });

  test("a change that started before a failure can be told apart from a later one", async () => {
    const seen: number[] = [];
    const stop = onSaved((startedAt) => seen.push(startedAt));
    let finish = () => {};
    answer(() => new Promise((resolve) => (finish = () => resolve(Response.json({})))));
    const slow = request("/slow", { method: "PUT" });
    answer(async () => Response.json({}, { status: 500 }));
    await request("/fails", { method: "PUT" }).catch(() => {});
    const reportedAt = lastStartedRequest();
    finish();
    await slow;
    expect(seen.every((startedAt) => startedAt > reportedAt)).toBe(false);
    answer(async () => Response.json({}));
    await request("/later", { method: "PUT" });
    expect(seen.at(-1)).toBeGreaterThan(reportedAt);
    stop();
  });
});
