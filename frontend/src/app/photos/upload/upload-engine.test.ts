import { describe, expect, test } from "bun:test";
import { USER_CHANGED_KEY } from "@backend/shared/session";
import { UploadEngine, type UploadEngineOptions, type UploadTransport } from "./upload-engine";

const file = (name: string, content = "0123456789") => new File([content], name, { lastModified: 1_700_000_000_000 });

function server(overrides: Partial<UploadTransport> = {}) {
  const received = new Map<string, string>();
  const log: string[] = [];
  const transport: UploadTransport = {
    start: async (body) => {
      log.push(`start ${body.name}`);
      return { status: "ready", uploadId: body.name, offset: received.get(body.name)?.length ?? 0, chunkBytes: 4 };
    },
    chunk: async (id, offset, chunk) => {
      const next = (received.get(id) ?? "").slice(0, offset) + (await chunk.text());
      received.set(id, next);
      return { offset: next.length };
    },
    finish: async (id) => ({ status: "created", assetId: id }),
    ...overrides,
  };
  return { transport, received, log };
}

const failure = (status: number, data?: Record<string, unknown>) => Object.assign(new Error(`status ${status}`), { status, data });

function settled(engine: UploadEngine): Promise<void> {
  return new Promise((resolve) => {
    const check = () => {
      if (engine.getSnapshot().pending === 0) resolve();
    };
    engine.subscribe(check);
    check();
  });
}

const make = (transport: UploadTransport, options: UploadEngineOptions = {}) =>
  new UploadEngine(transport, { chunkBytes: 4, sleep: async () => {}, ...options });

describe("UploadEngine", () => {
  test("uploads in chunks with a hash and the target event", async () => {
    const bodies: unknown[] = [];
    const fake = server();
    const start = fake.transport.start;
    fake.transport.start = (body) => {
      bodies.push(body);
      return start(body);
    };
    const engine = make(fake.transport);
    engine.add([{ file: file("a.jpg"), folder: "trip" }], { eventId: "e1" });
    await settled(engine);
    expect(fake.received.get("a.jpg")).toBe("0123456789");
    expect(bodies[0]).toMatchObject({ folder: "trip", eventId: "e1", sha256: expect.stringMatching(/^[0-9a-f]{64}$/) });
    expect(engine.getSnapshot()).toMatchObject({ done: 1, sentBytes: 10, totalBytes: 10 });
  });

  test("runs at most three files at once", async () => {
    let open = 0;
    let most = 0;
    const fake = server({
      finish: async (id) => {
        await Bun.sleep(5);
        open -= 1;
        return { status: "created", assetId: id };
      },
    });
    const start = fake.transport.start;
    fake.transport.start = (body) => {
      most = Math.max(most, ++open);
      return start(body);
    };
    const engine = make(fake.transport);
    engine.add(Array.from({ length: 7 }, (_, index) => ({ file: file(`${index}.jpg`) })));
    await settled(engine);
    expect(most).toBe(3);
    expect(engine.getSnapshot().done).toBe(7);
  });

  test("counts duplicates and rejects unsupported files", async () => {
    const engine = make(server({ start: async () => ({ status: "duplicate", assetId: "x" }) }).transport);
    engine.add([{ file: file("a.jpg") }, { file: file("notes.txt") }]);
    await settled(engine);
    expect(engine.getSnapshot()).toMatchObject({ duplicates: 1, failed: 1, done: 0 });
  });

  test("retries with back-off and continues at the offset the server names", async () => {
    const waits: number[] = [];
    const fake = server();
    const chunk = fake.transport.chunk;
    let calls = 0;
    fake.transport.chunk = async (id, offset, data, signal) => {
      calls += 1;
      if (calls === 2) throw failure(503);
      if (calls === 3) throw failure(409, { offset: 0 });
      return chunk(id, offset, data, signal);
    };
    const engine = make(fake.transport, { sleep: async (ms) => void waits.push(ms) });
    engine.add([{ file: file("a.jpg") }]);
    await settled(engine);
    expect(waits).toEqual([1000]);
    expect(fake.received.get("a.jpg")).toBe("0123456789");
    expect(fake.log.filter((line) => line.startsWith("start")).length).toBe(2);
  });

  test("gives up on a rejected file and can retry it", async () => {
    let reject = true;
    const fake = server();
    const start = fake.transport.start;
    fake.transport.start = async (body) => {
      if (reject) throw failure(400);
      return start(body);
    };
    const engine = make(fake.transport);
    engine.add([{ file: file("a.jpg") }]);
    await settled(engine);
    expect(engine.getSnapshot().items[0]).toMatchObject({ state: "error", error: "status 400" });
    reject = false;
    engine.retryFailed();
    await settled(engine);
    expect(engine.getSnapshot().done).toBe(1);
  });

  test("waits while offline and resumes afterwards", async () => {
    const fake = server();
    const chunk = fake.transport.chunk;
    let engine: UploadEngine | null = null;
    let cut = true;
    fake.transport.chunk = async (id, offset, data, signal) => {
      if (cut && offset === 4) {
        cut = false;
        engine!.setOnline(false);
        throw failure(0);
      }
      return chunk(id, offset, data, signal);
    };
    engine = make(fake.transport);
    engine.add([{ file: file("a.jpg") }]);
    await Bun.sleep(20);
    expect(engine.getSnapshot()).toMatchObject({ online: false, pending: 1 });
    expect(engine.getSnapshot().items[0].state).toBe("queued");
    engine.setOnline(true);
    await settled(engine);
    expect(fake.received.get("a.jpg")).toBe("0123456789");
  });

  test("stops at once when someone else logged in", async () => {
    let calls = 0;
    const fake = server({
      start: async () => {
        calls += 1;
        throw failure(409, { error: USER_CHANGED_KEY });
      },
    });
    const engine = make(fake.transport);
    engine.add([{ file: file("a.jpg") }]);
    await settled(engine);
    expect(calls).toBe(1);
    expect(engine.getSnapshot().failed).toBe(1);
  });

  test("forgets finished and busy files on a reset", async () => {
    const fake = server();
    const chunk = fake.transport.chunk;
    fake.transport.chunk = (id, ...rest) => (id === "b.jpg" ? new Promise(() => {}) : chunk(id, ...rest));
    const engine = make(fake.transport);
    engine.add([{ file: file("a.jpg") }, { file: file("b.jpg") }]);
    await Bun.sleep(20);
    expect(engine.getSnapshot()).toMatchObject({ done: 1, pending: 1 });
    engine.reset();
    expect(engine.getSnapshot().items).toEqual([]);
  });

  test("cancelling removes the file and drops the server upload", async () => {
    const cancelled: string[] = [];
    const fake = server({ chunk: () => new Promise(() => {}), cancel: async (id) => void cancelled.push(id) });
    const engine = make(fake.transport);
    engine.add([{ file: file("a.jpg") }]);
    await Bun.sleep(20);
    engine.cancelAll();
    expect(engine.getSnapshot().items).toEqual([]);
    expect(cancelled).toEqual(["a.jpg"]);
  });

  test("asks again when finishing times out and counts the file as uploaded", async () => {
    let finished = false;
    const fake = server({
      finish: async () => {
        finished = true;
        throw failure(504);
      },
    });
    const start = fake.transport.start;
    fake.transport.start = async (body) => (finished ? { status: "duplicate", assetId: "x" } : start(body));
    const engine = make(fake.transport);
    engine.add([{ file: file("a.jpg") }]);
    await settled(engine);
    expect(engine.getSnapshot()).toMatchObject({ done: 1, duplicates: 0, failed: 0 });
  });
});
