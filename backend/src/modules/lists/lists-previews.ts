import { eq } from "drizzle-orm";
import db from "../../db/client";
import { listItems, listOptions } from "../../db/schema";
import { LIST_ITEM_TITLE_MAX, normalizeLine, normalizeUrl } from "../../shared/lists";
import type { ListItem, ListOption } from "../../types/lists";
import { AppError, NotFoundError, ValidationError } from "../../utils/errors";
import { IMAGE_EXTENSIONS, removeUpload, saveUpload } from "../../utils/uploads";
import {
  defaultPreviewDeps,
  guardedGet,
  IMAGE_TYPES,
  PREVIEW_FAILED,
  PREVIEW_MAX_IMAGE_BYTES,
  type PreviewDeps,
} from "./link-fetch";
import { isUsablePreview, type LinkPreview, parseLinkPreview } from "./link-parser";
import { loadItem } from "./lists-items";
import { activeItem, ownedOption, toOption } from "./lists-records";

interface Fetched {
  preview: LinkPreview;
  image: string | null;
}

export function titleIsUrl(title: string, url: string | null): boolean {
  if (url === null) return false;
  const line = normalizeLine(title);
  return line === url || normalizeUrl(line) === url;
}

export class ListsPreviews {
  constructor(private readonly deps: PreviewDeps = defaultPreviewDeps) {}

  async previewItem(userId: number, id: string): Promise<ListItem> {
    const item = activeItem(userId, id);
    if (!item.url) throw new ValidationError("lists.previewNeedsUrl");
    const fetched = await this.fetchPreview(item.url, item.imageFile === null);
    const kept = db.transaction(() => {
      const row = db.select().from(listItems).where(eq(listItems.id, id)).get();
      if (!row) return false;
      const price = row.priceCents === null ? fetched.preview.priceCents : null;
      const max = price !== null && fetched.preview.priceMaxCents !== null ? fetched.preview.priceMaxCents : null;
      const takeImage = fetched.image !== null && row.imageFile === null;
      const changes = {
        ...(price !== null ? { priceCents: price, priceMaxCents: max } : {}),
        ...(fetched.preview.title && titleIsUrl(row.title, row.url) ? { title: clip(fetched.preview.title) } : {}),
        ...(takeImage ? { imageFile: fetched.image } : {}),
      };
      if (Object.keys(changes).length > 0) db.update(listItems).set(changes).where(eq(listItems.id, id)).run();
      return takeImage;
    });
    if (fetched.image !== null && !kept) await removeUpload(fetched.image);
    return loadItem(id);
  }

  async previewOption(userId: number, id: string): Promise<ListOption> {
    const option = ownedOption(userId, id);
    if (option.deletedAt) throw new NotFoundError("lists.optionNotFound");
    activeItem(userId, option.itemId);
    if (!option.url) throw new ValidationError("lists.previewNeedsUrl");
    const fetched = await this.fetchPreview(option.url, option.imageFile === null);
    const kept = db.transaction(() => {
      const row = db.select().from(listOptions).where(eq(listOptions.id, id)).get();
      if (!row) return false;
      const takeImage = fetched.image !== null && row.imageFile === null;
      const changes = {
        ...(row.priceCents === null && fetched.preview.priceCents !== null
          ? { priceCents: fetched.preview.priceCents }
          : {}),
        ...(fetched.preview.title && titleIsUrl(row.title, row.url) ? { title: clip(fetched.preview.title) } : {}),
        ...(takeImage ? { imageFile: fetched.image } : {}),
      };
      if (Object.keys(changes).length > 0) db.update(listOptions).set(changes).where(eq(listOptions.id, id)).run();
      return takeImage;
    });
    if (fetched.image !== null && !kept) await removeUpload(fetched.image);
    return toOption(ownedOption(userId, id));
  }

  private async fetchPreview(url: string, wantImage: boolean): Promise<Fetched> {
    const page = await guardedGet(url, "html", this.deps);
    const preview = parseLinkPreview(new TextDecoder().decode(page.body));
    if (!isUsablePreview(preview)) throw new AppError(502, PREVIEW_FAILED);
    const image = wantImage && preview.imageUrl ? await this.downloadImage(preview.imageUrl, page.url) : null;
    return { preview, image };
  }

  private async downloadImage(imageUrl: string, pageUrl: string): Promise<string | null> {
    try {
      const image = await guardedGet(new URL(imageUrl, pageUrl).href, "image", this.deps);
      const file = new File([image.body], `preview.${IMAGE_TYPES[image.contentType]}`, { type: image.contentType });
      const saved = await saveUpload({ file }, "lists", IMAGE_EXTENSIONS, PREVIEW_MAX_IMAGE_BYTES);
      return saved.filename;
    } catch (error) {
      if (error instanceof AppError || error instanceof TypeError) return null;
      throw error;
    }
  }
}

function clip(title: string): string {
  return title.slice(0, LIST_ITEM_TITLE_MAX);
}
