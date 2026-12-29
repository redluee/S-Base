import { onPageUserChange, pageUserId } from "@/lib/api/page-user";
import { photosApi } from "@/lib/api/photos";
import { notifyPhotosChanged } from "../shared/photos-bus";
import { UploadEngine } from "./upload-engine";
import type { UploadInput, UploadSnapshot } from "./upload-types";

export interface UploadDialogState {
  open: boolean;
  eventId?: string;
}

let engine: UploadEngine | null = null;
let dialog: UploadDialogState = { open: false };
let target: string | undefined;
let owner: number | null = null;
let refreshTimer: ReturnType<typeof setTimeout> | null = null;
const dialogListeners = new Set<() => void>();

const IDLE: UploadSnapshot = {
  items: [],
  online: true,
  pending: 0,
  done: 0,
  duplicates: 0,
  failed: 0,
  sentBytes: 0,
  totalBytes: 0,
};

function scheduleRefresh() {
  if (refreshTimer) return;
  refreshTimer = setTimeout(() => {
    refreshTimer = null;
    notifyPhotosChanged();
  }, 2500);
}

const warnBeforeUnload = (event: BeforeUnloadEvent) => event.preventDefault();

/** One engine per browser tab, so uploads continue while the user moves between pages. */
export function uploadEngine(): UploadEngine {
  if (engine) return engine;
  const created = new UploadEngine(
    {
      start: photosApi.startUpload,
      chunk: photosApi.uploadChunk,
      finish: photosApi.finishUpload,
      cancel: photosApi.cancelUpload,
    },
    { onUploaded: scheduleRefresh },
  );
  created.setOnline(navigator.onLine);
  window.addEventListener("online", () => created.setOnline(true));
  window.addEventListener("offline", () => created.setOnline(false));
  owner = pageUserId();
  onPageUserChange(() => {
    const user = pageUserId();
    if (user === null || user === owner) return;
    if (owner !== null) created.reset();
    owner = user;
  });
  created.subscribe(() => {
    if (created.getSnapshot().pending > 0) window.addEventListener("beforeunload", warnBeforeUnload);
    else window.removeEventListener("beforeunload", warnBeforeUnload);
  });
  engine = created;
  return created;
}

export const subscribeUploads = (listener: () => void) => uploadEngine().subscribe(listener);
export const uploadSnapshot = () => uploadEngine().getSnapshot();
export const idleUploads = () => IDLE;

export function addUploads(inputs: UploadInput[], eventId = dialog.open ? dialog.eventId : target): void {
  if (inputs.length === 0) return;
  uploadEngine().add(inputs, { eventId });
  setDialog({ open: true, eventId });
}

function setDialog(next: UploadDialogState) {
  dialog = next;
  for (const listener of dialogListeners) listener();
}

export const openUpload = (eventId = target) => setDialog({ open: true, eventId });
export const closeUpload = () => setDialog({ open: false });

export const uploadDialog = {
  subscribe(listener: () => void) {
    dialogListeners.add(listener);
    return () => {
      dialogListeners.delete(listener);
    };
  },
  get: () => dialog,
};

/** The event page sets this so that dropped and picked files land in that event. */
export function setUploadTarget(eventId: string | undefined): void {
  target = eventId;
}
