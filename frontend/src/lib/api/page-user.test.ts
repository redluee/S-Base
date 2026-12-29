import { afterEach, describe, expect, it } from "bun:test";
import { PAGE_USER_HEADER, USER_CHANGED_KEY } from "@backend/shared/session";
import { classifyTodoError } from "@/app/todo/offline-todo";
import { classifyError } from "@/app/lists/engine/ops";
import { ApiError, request, requestForm } from "./core";
import { onPageUserChange, pageUserChanged, setPageUser } from "./page-user";

const originalFetch = globalThis.fetch;

function answerWith(status: number, body: unknown): Headers[] {
  const seen: Headers[] = [];
  globalThis.fetch = (async (_url: string, init?: RequestInit) => {
    seen.push(new Headers(init?.headers));
    return new Response(JSON.stringify(body), { status });
  }) as typeof fetch;
  return seen;
}

describe("page user", () => {
  afterEach(() => {
    globalThis.fetch = originalFetch;
    setPageUser(null);
  });

  it("says who the page is for on every request once that is known", async () => {
    const seen = answerWith(200, {});
    await request("/todo");
    setPageUser(7);
    await request("/todo");
    await requestForm("/todo", new FormData());
    expect(seen.map((headers) => headers.get(PAGE_USER_HEADER))).toEqual([null, "7", "7"]);
  });

  it("reports that someone else logged in until the page has a user again", async () => {
    answerWith(409, { error: USER_CHANGED_KEY });
    setPageUser(7);
    const changes: boolean[] = [];
    const stop = onPageUserChange(() => changes.push(pageUserChanged()));
    await expect(request("/todo")).rejects.toThrow(ApiError);
    await expect(request("/todo")).rejects.toThrow(ApiError);
    setPageUser(8);
    stop();
    expect(changes).toEqual([true, false]);
  });

  it("keeps waiting changes instead of dropping them", () => {
    const changed = new ApiError(USER_CHANGED_KEY, 409);
    expect(classifyTodoError(changed)).toBe("transient");
    expect(classifyError(changed)).toBe("transient");
    expect(classifyError(new ApiError("lists.other", 409))).toBe("permanent");
  });
});
