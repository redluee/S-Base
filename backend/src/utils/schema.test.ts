import { describe, expect, it } from "bun:test";
import { Elysia, t } from "elysia";
import { literals } from "./schema";

const app = new Elysia().post("/", ({ body }) => body, {
  body: t.Object({
    status: t.Optional(literals(["open", "done"])),
    sizes: t.Optional(t.Partial(t.Record(literals(["a", "b"]), literals(["small", "wide"])))),
  }),
});

const post = (body: unknown) =>
  app.handle(
    new Request("http://localhost/", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body),
    }),
  );

describe("literals", () => {
  it("leaves absent optional values absent instead of filling in the first one", async () => {
    expect(await (await post({})).json()).toEqual({});
    expect(await (await post({ sizes: { b: "wide" } })).json()).toEqual({ sizes: { b: "wide" } });
  });

  it("rejects values outside the vocabulary", async () => {
    expect((await post({ status: "nope" })).status).toBe(422);
  });
});
