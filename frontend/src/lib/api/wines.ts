import { request as clientRequest, uploadFormDataWithProgress, type Fetcher } from "./core";
import type { WineCreateInput, WineScan, WineUpdateInput } from "@backend/types/recipes";
import type { Wine } from "./types";

export const createWinesApi = (request: Fetcher) => ({
  list: (type?: string, q?: string, sortBy?: string, sortOrder?: string) => {
    const params = new URLSearchParams();
    if (type) params.set("type", type);
    if (q) params.set("q", q);
    if (sortBy) params.set("sortBy", sortBy);
    if (sortOrder) params.set("sortOrder", sortOrder);
    const qs = params.toString();
    return request<Wine[]>(`/wines${qs ? `?${qs}` : ""}`);
  },
  get: (id: number) => request<Wine>(`/wines/${id}`),
  create: (data: WineCreateInput) =>
    request<Wine>("/wines", { method: "POST", body: JSON.stringify(data) }),
  update: (id: number, data: WineUpdateInput) =>
    request<Wine>(`/wines/${id}`, { method: "PUT", body: JSON.stringify(data) }),
  delete: (id: number) =>
    request<{ success: boolean }>(`/wines/${id}`, { method: "DELETE" }),
  scan: (imageUrl: string) =>
    request<WineScan>("/wines/scan", { method: "POST", body: JSON.stringify({ imageUrl }) }),
  uploadPhoto: async (file: File | Blob, fileName?: string, onProgress?: (progress: number) => void) => {
    return uploadFormDataWithProgress<{ filePath: string }>(
      "/wines/upload",
      file,
      fileName,
      onProgress
    );
  },
});

export const winesApi = createWinesApi(clientRequest);
