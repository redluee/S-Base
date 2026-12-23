import { beforeEach, describe, expect, it } from "bun:test";
import { existsSync } from "node:fs";
import { basename } from "node:path";
import { uploadPath } from "../../utils/uploads";
import { ListsService } from ".";
import type { PreviewDeps } from "./link-fetch";
import { expectErrorAsync, newId, resetLists, seedItem, seedList } from "./lists-test-helpers";

const PAGE = `<html><head><title>Fallback</title>
<script type="application/ld+json">{"@type":"Product","name":"Brood rooster","image":"/img/a.png",
"offers":{"priceCurrency":"EUR","lowPrice":"30","highPrice":"45,50"}}</script></head></html>`;

const requested: string[] = [];

function fakeDeps(page = PAGE, imageType = "image/png"): PreviewDeps {
  return {
    lookup: async () => ["93.184.216.34"],
    fetch: async (url) => {
      requested.push(url);
      if (url.endsWith(".png"))
        return new Response(new Uint8Array([137, 80, 78, 71]), { headers: { "content-type": imageType } });
      return new Response(page, { headers: { "content-type": "text/html" } });
    },
  };
}

let adminId: number;
let testerId: number;
let listId: string;

function wish(service: ListsService, patch: { title?: string; url?: string | null; priceCents?: number | null }) {
  const id = newId();
  return service.items.upsertItem(adminId, id, { listId, title: "x", url: "https://shop.example.com/p", ...patch });
}

describe("link preview", () => {
  beforeEach(async () => {
    ({ adminId, testerId } = await resetLists());
    listId = seedList(new ListsService(), adminId);
    requested.length = 0;
  });

  it("fills price, range, image and a title that still equals the url", async () => {
    const service = new ListsService(fakeDeps());
    const item = wish(service, { title: "https://shop.example.com/p" });
    const result = await service.previews.previewItem(adminId, item.id);
    expect(result).toMatchObject({ title: "Brood rooster", priceCents: 3000, priceMaxCents: 4550 });
    expect(result.imageUrl).toMatch(/^\/api\/uploads\/list_[0-9a-f-]+\.png$/);
    expect(existsSync(uploadPath(basename(result.imageUrl ?? "")))).toBe(true);
    expect(requested).toEqual(["https://shop.example.com/p", "https://shop.example.com/img/a.png"]);
  });

  it("matches a title that equals the url without the scheme", async () => {
    const service = new ListsService(fakeDeps());
    const item = wish(service, { title: "shop.example.com/p" });
    expect((await service.previews.previewItem(adminId, item.id)).title).toBe("Brood rooster");
  });

  it("never overwrites filled fields", async () => {
    const service = new ListsService(fakeDeps());
    const item = wish(service, { title: "Mijn eigen titel", priceCents: 999 });
    const first = await service.previews.previewItem(adminId, item.id);
    expect(first).toMatchObject({ title: "Mijn eigen titel", priceCents: 999, priceMaxCents: null });
    expect(first.imageUrl).not.toBeNull();
    requested.length = 0;
    const second = await service.previews.previewItem(adminId, item.id);
    expect(second.imageUrl).toBe(first.imageUrl);
    expect(requested).toEqual(["https://shop.example.com/p"]);
  });

  it("fills an option the same way", async () => {
    const service = new ListsService(fakeDeps());
    const item = wish(service, {});
    const optionId = newId();
    service.items.upsertOption(adminId, optionId, {
      itemId: item.id,
      title: "https://shop.example.com/p",
      url: "https://shop.example.com/p",
    });
    const option = await service.previews.previewOption(adminId, optionId);
    expect(option).toMatchObject({ title: "Brood rooster", priceCents: 3000 });
    expect(option.imageUrl).not.toBeNull();
  });

  it("changes nothing and answers lists.previewFailed when the page is blocked or fails", async () => {
    const blocked = new ListsService({ lookup: async () => ["10.0.0.1"], fetch: async () => new Response("x") });
    const item = wish(blocked, { title: "https://shop.example.com/p" });
    await expectErrorAsync(() => blocked.previews.previewItem(adminId, item.id), "lists.previewFailed");
    const refused = new ListsService({
      lookup: async () => ["93.184.216.34"],
      fetch: async () => new Response("no", { status: 404 }),
    });
    await expectErrorAsync(() => refused.previews.previewItem(adminId, item.id), "lists.previewFailed");
    expect(blocked.overview.snapshot(adminId).items[0]).toMatchObject({
      title: "https://shop.example.com/p",
      priceCents: null,
      imageUrl: null,
    });
  });

  it("keeps the other fields when only the image is refused", async () => {
    const service = new ListsService(fakeDeps(PAGE, "image/svg+xml"));
    const item = wish(service, { title: "https://shop.example.com/p" });
    const result = await service.previews.previewItem(adminId, item.id);
    expect(result).toMatchObject({ priceCents: 3000, imageUrl: null });
  });

  it("needs a url and respects ownership", async () => {
    const service = new ListsService(fakeDeps());
    const noUrl = wish(service, { url: null });
    await expectErrorAsync(() => service.previews.previewItem(adminId, noUrl.id), "lists.previewNeedsUrl");
    const item = wish(service, {});
    await expectErrorAsync(() => service.previews.previewItem(testerId, item.id), "lists.itemNotFound");
    await expectErrorAsync(() => service.previews.previewItem(adminId, newId()), "lists.itemNotFound");
    const optionId = newId();
    service.items.upsertOption(adminId, optionId, { itemId: item.id, title: "o", url: "https://shop.example.com/p" });
    await expectErrorAsync(() => service.previews.previewOption(testerId, optionId), "lists.optionNotFound");
    service.lifecycle.remove(adminId, "options", optionId);
    await expectErrorAsync(() => service.previews.previewOption(adminId, optionId), "lists.optionNotFound");
    expect(requested).toEqual([]);
    expect(seedItem(service, adminId, listId)).toBeString();
  });
});
