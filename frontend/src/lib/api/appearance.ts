import type { Appearance, AppearanceChange } from "@backend/shared/appearance";
import { type Fetcher, request as clientRequest } from "./core";

export const createAppearanceApi = (request: Fetcher) => ({
  get: () => request<Appearance>("/appearance"),
  /** Outlives the page, so a change made just before leaving is not lost. */
  change: (change: AppearanceChange) =>
    request<Appearance>("/appearance", { method: "PATCH", body: JSON.stringify(change), keepalive: true }),
});

export const appearanceApi = createAppearanceApi(clientRequest);
