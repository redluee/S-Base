import { USER_CHANGED_KEY } from "@backend/shared/session";
import { t } from "../lang";
import { asWrite } from "../page-refresh";
import { markPageUserChanged, pageUserHeaders } from "./page-user";
import { announceSaved, startRequest } from "./saved-signal";

export class ApiError extends Error {
  status: number;
  key: string;
  data?: Record<string, unknown>;
  constructor(key: string, status: number, data?: Record<string, unknown>) {
    super(translateErrorKey(key, data));
    this.name = "ApiError";
    this.key = key;
    this.status = status;
    this.data = data;
  }
}

function translateErrorKey(key: string, data?: Record<string, unknown>): string {
  const params: Record<string, string> = {};
  for (const [k, v] of Object.entries(data ?? {})) {
    if (k !== "error") params[k] = Array.isArray(v) ? v.join(", ") : String(v);
  }
  return t(key, params);
}

/** The session belongs to someone else now: keep what was not sent yet, for the user it was made by. */
export function isUserChanged(error: unknown): boolean {
  return error instanceof ApiError && error.key === USER_CHANGED_KEY;
}

export function apiErrorMessage(error: unknown, fallbackKey: string): string {
  return error instanceof ApiError ? error.message : t(fallbackKey);
}

function parseJsonObject(text: string): Record<string, unknown> | null {
  try {
    const json = JSON.parse(text);
    return json && typeof json === "object" && !Array.isArray(json) ? json : null;
  } catch {
    return null;
  }
}

// An answer without a JSON body comes from something in between (Next, Cloudflare), so its text
// or HTML page is not meant for the user.
export function errorFromBody(status: number, statusText: string, text: string): ApiError {
  const json = parseJsonObject(text);
  if (json?.error === USER_CHANGED_KEY) markPageUserChanged();
  if (json) return new ApiError(typeof json.error === "string" ? json.error : statusText, status, json);
  if (status === 413) return new ApiError("upload.tooLarge", status);
  return new ApiError(status >= 500 || !statusText ? "common.serverError" : statusText, status);
}

export type Fetcher = <T>(path: string, init?: RequestInit) => Promise<T>;

const isWrite = (init?: RequestInit) => init?.method !== undefined && init.method !== "GET";

export function request<T>(path: string, init?: RequestInit): Promise<T> {
  return isWrite(init) ? asWrite(() => send<T>(path, init)) : send<T>(path, init);
}

/**
 * For work that goes on in the background for a long time, such as uploading files in parts. It says nothing about
 * what the user is doing on the page, so it clears no error message and does not hold up a refresh.
 */
export function requestInBackground<T>(path: string, init?: RequestInit): Promise<T> {
  return send<T>(path, init, false);
}

async function send<T>(path: string, init?: RequestInit, announce = true): Promise<T> {
  const startedAt = startRequest();
  const res = await fetch(`/api${path}`, {
    credentials: "include",
    ...init,
    headers: {
      "Content-Type": "application/json",
      ...pageUserHeaders(),
      ...init?.headers,
    },
  });
  if (!res.ok) {
    const text = await res.text().catch(() => "");
    throw errorFromBody(res.status, res.statusText, text);
  }
  if (announce && isWrite(init)) announceSaved(startedAt);
  return res.json();
}

export async function fetchBlob(url: string): Promise<Blob | null> {
  const res = await fetch(url, { credentials: "include" });
  return res.ok ? res.blob() : null;
}

export function requestForm<T>(path: string, body: FormData): Promise<T> {
  return asWrite(() => sendForm<T>(path, body));
}

async function sendForm<T>(path: string, body: FormData): Promise<T> {
  const startedAt = startRequest();
  const res = await fetch(`/api${path}`, {
    method: "POST",
    body,
    credentials: "include",
    headers: pageUserHeaders(),
  });
  if (!res.ok) {
    const text = await res.text().catch(() => "");
    throw errorFromBody(res.status, res.statusText, text);
  }
  announceSaved(startedAt);
  return res.json();
}

const MIME_TYPE_EXTENSIONS: Record<string, string> = {
  "image/jpeg": "jpg",
  "image/png": "png",
  "image/webp": "webp",
  "image/avif": "avif",
  "image/gif": "gif",
  "image/svg+xml": "svg",
};

export async function uploadFormDataWithProgress<T>(
  path: string,
  file: File | Blob,
  fileName?: string,
  onProgress?: (progress: number) => void
): Promise<T> {
  return asWrite(() => new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    xhr.open("POST", `/api${path}`, true);
    xhr.withCredentials = true;
    for (const [name, value] of Object.entries(pageUserHeaders())) xhr.setRequestHeader(name, value);

    if (xhr.upload && onProgress) {
      xhr.upload.onprogress = (event) => {
        if (event.lengthComputable) {
          const percent = Math.round((event.loaded / event.total) * 100);
          onProgress(percent);
        }
      };
    }

    xhr.onload = () => {
      if (xhr.status >= 200 && xhr.status < 300) {
        try {
          const res = JSON.parse(xhr.responseText);
          resolve(res);
        } catch {
          reject(new ApiError("upload.invalidResponse", xhr.status));
        }
      } else {
        reject(errorFromBody(xhr.status, xhr.statusText || `Upload failed with status ${xhr.status}`, xhr.responseText));
      }
    };

    xhr.onerror = () => {
      reject(new ApiError("upload.networkError", 0));
    };

    const formData = new FormData();
    // The backend trusts the extension and serves uploads with a matching
    // Content-Type + nosniff, so the name must follow the actual (possibly
    // re-encoded) bytes rather than the original filename.
    const baseName = fileName || (file as File).name || "upload";
    const nameWithoutExt = baseName.replace(/\.[^./]+$/, "") || "upload";
    const ext = MIME_TYPE_EXTENSIONS[file.type] ?? baseName.split(".").pop() ?? "jpg";
    const name = `${nameWithoutExt}.${ext}`;
    formData.append("file", file, name);
    xhr.send(formData);
  }));
}
