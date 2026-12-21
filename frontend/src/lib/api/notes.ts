import { request as clientRequest, requestForm, type Fetcher } from "./core";
import type {
  NotesFileResult,
  NotesGsdCategoryChoice,
  NotesItem,
  NotesSearchHit,
  NotesSyncRequest,
  NotesSyncResponse,
  NotesVersion,
} from "@backend/types/notes";
import type { NotesImportResult } from "@backend/types/notes-import";

const json = (method: string, body?: unknown): RequestInit => ({
  method,
  ...(body === undefined ? {} : { body: JSON.stringify(body) }),
});

export const createNotesApi = (request: Fetcher) => ({
  sync: (body: NotesSyncRequest) => request<NotesSyncResponse>("/notes/sync", json("POST", body)),
  item: (id: string) => request<NotesItem>(`/notes/items/${id}`),
  versions: (id: string) => request<NotesVersion[]>(`/notes/items/${id}/versions`),
  resolve: (id: string, revision: number, deviceId: string) =>
    request<NotesItem>(`/notes/items/${id}/resolve`, json("POST", { revision, deviceId })),
  purge: (id: string) => request<{ success: true }>(`/notes/items/${id}/purge`, json("DELETE")),
  search: (q: string, limit = 50) =>
    request<NotesSearchHit[]>(`/notes/search?q=${encodeURIComponent(q)}&limit=${limit}`),
  findFile: (hash: string) => request<NotesFileResult>(`/notes/files/${hash}`),
  importGsd: (choices: NotesGsdCategoryChoice[], dryRun: boolean) =>
    request<NotesImportResult>("/notes/import/gsd", json("POST", { choices, dryRun })),
});

export const notesApi = {
  ...createNotesApi(clientRequest),
  uploadFile: (file: File) => {
    const form = new FormData();
    form.append("file", file);
    return requestForm<NotesFileResult>("/notes/files", form);
  },
  importObsidian: (file: File, dryRun: boolean) => {
    const form = new FormData();
    form.append("file", file);
    form.append("dryRun", String(dryRun));
    return requestForm<NotesImportResult>("/notes/import/obsidian", form);
  },
  exportUrl: (kind: "full" | "safe") => `/api/notes/export/${kind}`,
};
