import { expect, test } from "bun:test";
import type { TodoSnapshot, TodoTask, TodoTaskInput, TodoTaskPatch } from "@backend/types/todo";
import { ApiError } from "@/lib/api/core";
import { memoryStorage } from "@/lib/offline-storage";
import { createTodoEngine } from "./todo-engine";
import type { TodoTransport } from "./todo-transport";

type State = "open" | "done" | "deleted";
interface Expected {
  notes: string;
  state: State;
}

const RUNS = 80;
const STEPS = 25;

/** Repeatable random numbers: a run that fails can be played again with its seed. */
function randomFrom(seed: number) {
  let value = seed + 1;
  return () => {
    value = (value * 48271) % 2147483647;
    return value / 2147483647;
  };
}

/** A server that follows the rules of the real one, behind a connection that loses requests and answers. */
function fakeServer(random: () => number) {
  const rows: { task: TodoTask; state: State; clientKey?: string }[] = [];
  const connection = { failures: 0.3, online: true };
  const find = (id: number, wanted: State[]) => {
    const row = rows.find((r) => r.task.id === id && wanted.includes(r.state));
    if (!row) throw new ApiError("todo.taskNotFound", 404);
    return row;
  };
  const change = (id: number, from: State, to: State) => {
    const row = find(id, ["open", "done"]);
    if (row.state !== from) throw new ApiError("todo.alreadyCompleted", 409);
    row.state = to;
    return { task: row.task, completedCount: rows.filter((r) => r.state === "done").length };
  };
  const create = ({ title, clientKey }: TodoTaskInput) => {
    const known = rows.find((r) => r.clientKey === clientKey);
    if (known) return known.task;
    const task = { id: rows.length + 1, title, notes: "", position: -rows.length, completedAt: null } as TodoTask;
    rows.push({ task, state: "open", clientKey });
    return task;
  };
  const update = (id: number, patch: TodoTaskPatch) => {
    const row = find(id, ["open", "done"]);
    if (row.state === "done") throw new ApiError("todo.alreadyCompleted", 400);
    row.task = { ...row.task, ...patch };
    return row.task;
  };
  const undelete = (id: number) => {
    const row = find(id, ["open", "deleted"]);
    row.state = "open";
    return row.task;
  };
  const snapshot = (): TodoSnapshot => ({
    tasks: rows.filter((r) => r.state === "open").map((r) => r.task),
    recentCompleted: rows
      .filter((r) => r.state === "done")
      .map((r) => ({ ...r.task, completedAt: "2026-01-01T10:00:00.000Z", categoryName: null, categoryColor: null })),
    completedCount: rows.filter((r) => r.state === "done").length,
    categories: [],
    projects: [],
  });

  const lost = () => !connection.online || random() < connection.failures;
  const connect = (app: { closed: boolean }) => {
    const travel = async () => {
      await Bun.sleep(0);
      if (app.closed) await new Promise(() => {});
      if (lost()) throw new TypeError("Failed to fetch");
    };
    const over =
      <A extends unknown[], T>(work: (...args: A) => T) =>
      async (...args: A): Promise<T> => {
        await travel();
        const answer = work(...args);
        await travel();
        return answer;
      };
    return {
      snapshot: over(snapshot),
      tasks: {
        create: over(create),
        update: over(update),
        complete: over((id: number) => change(id, "open", "done")),
        uncomplete: over((id: number) => change(id, "done", "open")),
        remove: over((id: number) => {
          find(id, ["open", "done"]).state = "deleted";
          return { success: true as const };
        }),
        undelete: over(undelete),
      },
    } as unknown as TodoTransport;
  };
  return { connect, connection, rows, snapshot };
}

async function play(seed: number) {
  const random = randomFrom(seed);
  const pick = <T>(items: T[]) => items[Math.floor(random() * items.length)];
  const server = fakeServer(random);
  const storage = memoryStorage();
  const expected = new Map<string, Expected>();
  const ids = new Map<string, number>();

  const open = () => {
    const app = { closed: false };
    return Object.assign(app, {
      engine: createTodoEngine({
        api: server.connect(app),
        storage: {
          ...storage,
          set: (key, value) => !app.closed && storage.set(key, value),
          remove: (key) => !app.closed && storage.remove(key),
        },
        initial: server.snapshot(),
        isOnline: () => server.connection.online,
        events: () => ({ onRemap: (_, task) => void ids.set(task.title, task.id), onSynced: () => {} }),
        retryDelayMs: 2,
      }),
    });
  };
  let app = open();
  let running: Promise<unknown>[] = [];

  const act = async () => {
    const { tasks } = app.engine.transport;
    const title = pick([...expected.keys()].filter((name) => ids.has(name)));
    if (!title || random() < 0.25) {
      const name = `task ${expected.size + 1}`;
      expected.set(name, { notes: "", state: "open" });
      const created = tasks.create({ title: name }).then((task) => ids.has(name) || ids.set(name, task.id));
      await Promise.race([created, Bun.sleep(20)]);
      return;
    }
    const id = ids.get(title) as number;
    const wanted = expected.get(title) as Expected;
    const choice = random();
    if (wanted.state === "done") {
      wanted.state = "open";
      running.push(tasks.uncomplete(id));
    } else if (wanted.state === "deleted") {
      wanted.state = "open";
      running.push(tasks.undelete(id));
    } else if (choice < 0.4) {
      wanted.notes = `note ${random()}`;
      running.push(tasks.update(id, { notes: wanted.notes }));
    } else {
      wanted.state = choice < 0.7 ? "done" : "deleted";
      running.push(choice < 0.7 ? tasks.complete(id) : tasks.remove(id));
    }
  };

  for (let step = 0; step < STEPS; step += 1) {
    const choice = random();
    if (choice < 0.8) await act();
    else if (choice < 0.9) {
      server.connection.online = !server.connection.online;
      if (server.connection.online) void app.engine.sync();
    } else if (choice < 0.93 && server.connection.online) {
      app.closed = true;
      app.engine.dispose();
      running = [];
      app = open();
      for (const [name, { state }] of expected) if (state === "deleted") ids.delete(name);
    } else await Bun.sleep(1);
  }
  await Promise.all(running);
  Object.assign(server.connection, { failures: 0, online: true });
  for (let i = 0; i < 4; i += 1) await app.engine.sync();
  app.engine.dispose();

  const result = server.rows.map(({ task, state }) => [task.title, { notes: task.notes, state }] as const);
  expect({ seed, tasks: Object.fromEntries(result) }).toEqual({ seed, tasks: Object.fromEntries(expected) });
  expect(result).toHaveLength(expected.size);
}

test("whatever goes wrong on the way, the server ends with what the user did", async () => {
  for (let seed = 0; seed < RUNS; seed += 1) await play(seed);
}, 30_000);
