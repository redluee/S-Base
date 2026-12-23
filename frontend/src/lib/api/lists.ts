import { requestForm, request as clientRequest, type Fetcher } from "./core";
import type {
  EntityPatches,
  ListEntity,
  ListItem,
  ListOption,
  ListRun,
  ListsSnapshot,
} from "@backend/types/lists";

type Success = { success: true };

export interface ListEntityRows {
  lists: ListsSnapshot["lists"][number];
  groups: ListsSnapshot["groups"][number];
  items: ListItem;
  options: ListOption;
  runs: ListRun;
}

export interface CheckBody {
  itemId: string;
  day: string;
  checked: boolean;
}

export type ImageEntity = "items" | "options";

const json = (method: string, body?: unknown): RequestInit => ({
  method,
  ...(body === undefined ? {} : { body: JSON.stringify(body) }),
});

export const createListsApi = (request: Fetcher) => ({
  snapshot: () => request<ListsSnapshot>("/lists"),
  put: <E extends ListEntity>(entity: E, id: string, body: EntityPatches[E]) =>
    request<ListEntityRows[E]>(`/lists/${entity}/${id}`, json("PUT", body)),
  remove: (entity: ListEntity, id: string) => request<Success>(`/lists/${entity}/${id}`, json("DELETE")),
  restore: <E extends ListEntity>(entity: E, id: string) =>
    request<ListEntityRows[E]>(`/lists/${entity}/${id}/restore`, json("POST")),
  check: (runId: string, body: CheckBody) => request<ListRun>(`/lists/runs/${runId}/checks`, json("PUT", body)),
  preview: <E extends ImageEntity>(entity: E, id: string) =>
    request<ListEntityRows[E]>(`/lists/${entity}/${id}/preview`, json("POST")),
  removeImage: <E extends ImageEntity>(entity: E, id: string) =>
    request<ListEntityRows[E]>(`/lists/${entity}/${id}/image`, json("DELETE")),
});

export type ListsApi = ReturnType<typeof createListsApi>;

export const listsApi = {
  ...createListsApi(clientRequest),
  uploadImage: <E extends ImageEntity>(entity: E, id: string, file: Blob) => {
    const body = new FormData();
    body.append("file", file, file instanceof File ? file.name : "image.jpg");
    return requestForm<ListEntityRows[E]>(`/lists/${entity}/${id}/image`, body);
  },
};
