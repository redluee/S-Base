import { beforeEach, describe, expect, it } from "bun:test";
import { existsSync } from "node:fs";
import { basename } from "node:path";
import { uploadPath } from "../../utils/uploads";
import { ListsService } from ".";
import { expectErrorAsync, newId, resetLists, seedItem, seedList } from "./lists-test-helpers";

const service = new ListsService();
let adminId: number;
let testerId: number;
let itemId: string;

const png = (name = "photo.png") => ({
  file: new File([new Uint8Array([137, 80, 78, 71])], name, { type: "image/png" }),
});
const pathOf = (imageUrl: string | null) => uploadPath(basename(imageUrl ?? ""));

describe("list images", () => {
  beforeEach(async () => {
    ({ adminId, testerId } = await resetLists());
    itemId = seedItem(service, adminId, seedList(service, adminId));
  });

  it("stores an image under the list_ prefix and returns its url", async () => {
    const item = await service.images.setItemImage(adminId, itemId, png());
    expect(item.imageUrl).toMatch(/^\/api\/uploads\/list_[0-9a-f-]+\.png$/);
    expect(existsSync(pathOf(item.imageUrl))).toBe(true);
    expect(service.overview.snapshot(adminId).items[0].imageUrl).toBe(item.imageUrl);
  });

  it("deletes the old file when an image is replaced or removed", async () => {
    const first = await service.images.setItemImage(adminId, itemId, png());
    const second = await service.images.setItemImage(adminId, itemId, png("other.jpg"));
    expect(second.imageUrl).not.toBe(first.imageUrl);
    expect(existsSync(pathOf(first.imageUrl))).toBe(false);
    expect(existsSync(pathOf(second.imageUrl))).toBe(true);
    const cleared = await service.images.clearItemImage(adminId, itemId);
    expect(cleared.imageUrl).toBeNull();
    expect(existsSync(pathOf(second.imageUrl))).toBe(false);
    expect((await service.images.clearItemImage(adminId, itemId)).imageUrl).toBeNull();
  });

  it("does the same for options", async () => {
    const optionId = newId();
    service.items.upsertOption(adminId, optionId, { itemId, title: "o" });
    const first = await service.images.setOptionImage(adminId, optionId, png());
    const second = await service.images.setOptionImage(adminId, optionId, png());
    expect(existsSync(pathOf(first.imageUrl))).toBe(false);
    expect(existsSync(pathOf(second.imageUrl))).toBe(true);
    expect((await service.images.clearOptionImage(adminId, optionId)).imageUrl).toBeNull();
    expect(existsSync(pathOf(second.imageUrl))).toBe(false);
  });

  it("rejects missing files, non-images and oversized files, and keeps the old image", async () => {
    const kept = await service.images.setItemImage(adminId, itemId, png());
    await expectErrorAsync(() => service.images.setItemImage(adminId, itemId, {}), "upload.noFile");
    await expectErrorAsync(
      () =>
        service.images.setItemImage(adminId, itemId, { file: new File(["x"], "notes.txt", { type: "text/plain" }) }),
      "upload.typeNotAllowed",
    );
    const big = new File([new Uint8Array(10 * 1024 * 1024 + 1)], "big.png", { type: "image/png" });
    await expectErrorAsync(() => service.images.setItemImage(adminId, itemId, { file: big }), "upload.tooLarge");
    expect(service.overview.snapshot(adminId).items[0].imageUrl).toBe(kept.imageUrl);
    expect(existsSync(pathOf(kept.imageUrl))).toBe(true);
  });

  it("enforces ownership and leaves no file behind for someone else", async () => {
    const optionId = newId();
    service.items.upsertOption(adminId, optionId, { itemId, title: "o" });
    await expectErrorAsync(() => service.images.setItemImage(testerId, itemId, png()), "lists.itemNotFound");
    await expectErrorAsync(() => service.images.clearItemImage(testerId, itemId), "lists.itemNotFound");
    await expectErrorAsync(() => service.images.setOptionImage(testerId, optionId, png()), "lists.optionNotFound");
    await expectErrorAsync(() => service.images.clearOptionImage(testerId, optionId), "lists.optionNotFound");
    service.lifecycle.remove(adminId, "items", itemId);
    await expectErrorAsync(() => service.images.setItemImage(adminId, itemId, png()), "lists.itemNotFound");
    await expectErrorAsync(() => service.images.setOptionImage(adminId, optionId, png()), "lists.itemNotFound");
  });

  it("limits reading to the owner", async () => {
    const optionId = newId();
    service.items.upsertOption(adminId, optionId, { itemId, title: "o" });
    const item = await service.images.setItemImage(adminId, itemId, png());
    const option = await service.images.setOptionImage(adminId, optionId, png());
    for (const url of [item.imageUrl, option.imageUrl]) {
      const name = basename(url ?? "");
      expect(service.images.isOwnedBy(adminId, name)).toBe(true);
      expect(service.images.isOwnedBy(testerId, name)).toBe(false);
    }
    expect(service.images.isOwnedBy(adminId, `list_${newId()}.png`)).toBe(false);
  });
});
