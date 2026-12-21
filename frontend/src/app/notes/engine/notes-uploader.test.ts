import { describe, expect, test } from "bun:test";
import type { Attachment, NotesItem, NotesItemOf } from "@backend/shared/notes";
import type { NotesFileResult } from "@backend/types/notes";
import { ApiError } from "@/lib/api/core";
import { createNotesUploader } from "./notes-uploader";
import { memoryUploadStorage } from "./pending-uploads-db";
import { entry, photo, result } from "./uploader-test-fixtures";

function setup(items: NotesItem[], upload: (file: File) => Promise<NotesFileResult>) {
  const map = new Map(items.map((i) => [i.id, i]));
  const storage = memoryUploadStorage();
  const updates: { id: string; attachments: Attachment[] }[] = [];
  let online = true;
  let time = 1000;
  let n = 0;
  const uploader = createNotesUploader({
    storage,
    upload,
    getItem: (id) => map.get(id),
    update: (e: NotesItemOf<"entry">, attachments) => {
      updates.push({ id: e.id, attachments });
      map.set(e.id, { ...e, data: { ...e.data, attachments } } as NotesItem);
    },
    isOnline: () => online,
    isReady: () => true,
    now: () => time,
    uuid: () => `u${++n}`,
  });
  return {
    uploader,
    storage,
    updates,
    map,
    setOnline: (value: boolean) => {
      online = value;
    },
    advance: (ms: number) => {
      time += ms;
    },
  };
}


describe("notes uploader", () => {
  test("keeps files captured offline and attaches them once online", async () => {
    const sent: string[] = [];
    const s = setup([entry("e1")], async (file) => {
      sent.push(file.name);
      return result(file.name);
    });
    s.setOnline(false);
    await s.uploader.queue("e1", [photo("a.jpg"), photo("b.jpg")]);
    await s.uploader.flush();
    expect(sent).toEqual([]);
    expect(s.storage.current()).toHaveLength(2);
    expect(s.uploader.getSnapshot().get("e1")?.map((p) => p.name)).toEqual(["a.jpg", "b.jpg"]);

    s.setOnline(true);
    await s.uploader.flush();
    expect(sent).toEqual(["a.jpg", "b.jpg"]);
    expect(s.updates.at(-1)?.attachments.map((a) => a.name)).toEqual(["a.jpg", "b.jpg"]);
    expect(s.updates.at(-1)?.attachments[0]?.kind).toBe("photo");
    expect(s.storage.current()).toEqual([]);
    expect(s.uploader.getSnapshot().size).toBe(0);
  });

  test("keeps the blob on failure and waits for the back-off", async () => {
    let fail = true;
    let calls = 0;
    const s = setup([entry("e1")], async (file) => {
      calls += 1;
      if (fail) throw new TypeError("network");
      return result(file.name);
    });
    await s.uploader.queue("e1", [photo("a.jpg")]);
    await s.uploader.flush();
    expect(calls).toBe(1);
    expect(s.storage.current()[0]?.attempts).toBe(1);

    fail = false;
    await s.uploader.flush();
    expect(calls).toBe(1);

    s.advance(2000);
    await s.uploader.flush();
    expect(calls).toBe(2);
    expect(s.storage.current()).toEqual([]);
  });

  test("marks a refused file as failed, stops retrying and lets the user remove it", async () => {
    let calls = 0;
    const s = setup([entry("e1")], async () => {
      calls += 1;
      throw new ApiError("upload.tooLarge", 400);
    });
    await s.uploader.queue("e1", [photo("a.jpg")]);
    await s.uploader.flush();
    s.advance(10 * 60_000);
    await s.uploader.flush();
    expect(calls).toBe(1);
    expect(s.storage.current()[0]?.failed).toBe("upload.tooLarge");
    const meta = s.uploader.getSnapshot().get("e1")?.[0];
    expect(meta?.failed).toBe("upload.tooLarge");
    await s.uploader.discard(meta?.id ?? "");
    expect(s.storage.current()).toEqual([]);
    expect(s.uploader.getSnapshot().size).toBe(0);
  });

  test("keeps the blob of a trashed entry and uploads it after a restore", async () => {
    let calls = 0;
    const s = setup([entry("e1", 5)], async (file) => {
      calls += 1;
      return result(file.name);
    });
    await s.uploader.queue("e1", [photo("a.jpg")]);
    await s.uploader.flush();
    expect(calls).toBe(0);
    expect(s.storage.current()).toHaveLength(1);
    s.map.set("e1", entry("e1"));
    await s.uploader.flush();
    expect(calls).toBe(1);
    expect(s.updates.at(-1)?.attachments.map((a) => a.name)).toEqual(["a.jpg"]);
    expect(s.storage.current()).toEqual([]);
  });

  test("keeps the blob while the entry is unknown (another tab may not have synced it yet)", async () => {
    let calls = 0;
    const s = setup([], async (file) => {
      calls += 1;
      return result(file.name);
    });
    await s.uploader.queue("elsewhere", [photo("b.jpg")]);
    await s.uploader.flush();
    expect(calls).toBe(0);
    expect(s.storage.current()).toHaveLength(1);

    s.map.set("elsewhere", entry("elsewhere"));
    await s.uploader.flush();
    expect(calls).toBe(1);
    expect(s.updates.at(-1)?.attachments.map((a) => a.name)).toEqual(["b.jpg"]);
    expect(s.storage.current()).toEqual([]);
  });

  test("drops the blob when its entry is purged", async () => {
    const s = setup([entry("e1")], async (file) => result(file.name));
    s.setOnline(false);
    await s.uploader.queue("e1", [photo("b.jpg")]);
    await s.uploader.discardEntry("e1");
    expect(s.storage.current()).toEqual([]);
    expect(s.uploader.getSnapshot().get("e1")).toBeUndefined();
  });

  test("still attaches an upload that finished after the entry was trashed", async () => {
    const s = setup([entry("e1")], async (file) => {
      s.map.set("e1", entry("e1", 5));
      return result(file.name);
    });
    await s.uploader.queue("e1", [photo("a.jpg")]);
    await s.uploader.flush();
    expect(s.updates.at(-1)?.attachments.map((a) => a.name)).toEqual(["a.jpg"]);
    expect(s.storage.current()).toEqual([]);
  });

  test("restores pending files from storage after a reload", async () => {
    const first = setup([entry("e1")], async (file) => result(file.name));
    first.setOnline(false);
    await first.uploader.queue("e1", [photo("a.jpg")]);
    const reloaded = createNotesUploader({
      storage: first.storage,
      upload: async (file) => result(file.name),
      getItem: () => undefined,
      update: () => undefined,
      isOnline: () => false,
      isReady: () => true,
    });
    await reloaded.load();
    expect(reloaded.getSnapshot().get("e1")?.[0]?.name).toBe("a.jpg");
  });

  test("does not upload before the cache is loaded", async () => {
    let calls = 0;
    const uploader = createNotesUploader({
      storage: memoryUploadStorage(),
      upload: async (file) => {
        calls += 1;
        return result(file.name);
      },
      getItem: () => undefined,
      update: () => undefined,
      isOnline: () => true,
      isReady: () => false,
    });
    await uploader.queue("e1", [photo("a.jpg")]);
    await uploader.flush();
    expect(calls).toBe(0);
    expect(uploader.getSnapshot().get("e1")).toHaveLength(1);
  });
});
