import type { AttachmentKind } from "@backend/shared/notes";

export function attachmentKindFromMime(mime: string | undefined | null, name = ""): AttachmentKind {
  const type = (mime ?? "").toLowerCase();
  if (type.startsWith("image/")) return "photo";
  if (type.startsWith("video/")) return "video";
  if (type.startsWith("audio/")) return "recording";
  if (!type) {
    const ext = name.slice(name.lastIndexOf(".") + 1).toLowerCase();
    if (["jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "avif", "bmp"].includes(ext)) return "photo";
    if (["mp4", "mov", "m4v", "webm", "3gp"].includes(ext)) return "video";
    if (["mp3", "m4a", "aac", "ogg", "oga", "opus", "wav", "flac"].includes(ext)) return "recording";
  }
  return "file";
}

export function formatFileSize(bytes: number | undefined | null): string {
  if (bytes === undefined || bytes === null || !Number.isFinite(bytes) || bytes < 0) return "";
  if (bytes < 1024) return `${bytes} B`;
  const units = ["KB", "MB", "GB"];
  let value = bytes / 1024;
  let unit = 0;
  while (value >= 1024 && unit < units.length - 1) {
    value /= 1024;
    unit += 1;
  }
  const rounded = value >= 10 || Number.isInteger(value) ? Math.round(value) : Math.round(value * 10) / 10;
  return `${rounded.toString().replace(".", ",")} ${units[unit]}`;
}

export function formatElapsed(seconds: number): string {
  const whole = Math.max(0, Math.floor(seconds));
  return `${Math.floor(whole / 60)}:${String(whole % 60).padStart(2, "0")}`;
}

const RECORDING_TYPES = ["audio/webm;codecs=opus", "audio/webm", "audio/mp4", "audio/ogg;codecs=opus"];

export function pickRecordingType(isSupported: (type: string) => boolean): string {
  return RECORDING_TYPES.find((type) => isSupported(type)) ?? "";
}

export function recordingFileName(mime: string, at: Date): string {
  const ext = mime.includes("mp4") ? "m4a" : mime.includes("ogg") ? "ogg" : "webm";
  const pad = (n: number) => String(n).padStart(2, "0");
  return `opname-${at.getFullYear()}${pad(at.getMonth() + 1)}${pad(at.getDate())}-${pad(at.getHours())}${pad(at.getMinutes())}.${ext}`;
}
