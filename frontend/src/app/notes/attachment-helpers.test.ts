import { describe, expect, it } from "bun:test";
import {
  attachmentKindFromMime,
  formatElapsed,
  formatFileSize,
  pickRecordingType,
  recordingFileName,
} from "./attachment-helpers";

describe("attachmentKindFromMime", () => {
  it("maps mime types to kinds", () => {
    expect(attachmentKindFromMime("image/png")).toBe("photo");
    expect(attachmentKindFromMime("video/mp4")).toBe("video");
    expect(attachmentKindFromMime("audio/webm")).toBe("recording");
    expect(attachmentKindFromMime("application/pdf")).toBe("file");
  });

  it("falls back to the extension when the mime type is empty", () => {
    expect(attachmentKindFromMime("", "clip.MOV")).toBe("video");
    expect(attachmentKindFromMime(undefined, "a.m4a")).toBe("recording");
    expect(attachmentKindFromMime("", "notes.zip")).toBe("file");
  });
});

describe("formatFileSize", () => {
  it("formats sizes", () => {
    expect(formatFileSize(512)).toBe("512 B");
    expect(formatFileSize(2048)).toBe("2 KB");
    expect(formatFileSize(1536)).toBe("1,5 KB");
    expect(formatFileSize(5 * 1024 * 1024)).toBe("5 MB");
    expect(formatFileSize(undefined)).toBe("");
  });
});

describe("recording helpers", () => {
  it("formats elapsed time", () => {
    expect(formatElapsed(0)).toBe("0:00");
    expect(formatElapsed(75.9)).toBe("1:15");
  });

  it("picks the first supported type", () => {
    expect(pickRecordingType((type) => type === "audio/mp4")).toBe("audio/mp4");
    expect(pickRecordingType(() => false)).toBe("");
  });

  it("names recordings by extension and time", () => {
    const at = new Date(2026, 0, 5, 9, 7);
    expect(recordingFileName("audio/webm;codecs=opus", at)).toBe("opname-20260105-0907.webm");
    expect(recordingFileName("audio/mp4", at)).toBe("opname-20260105-0907.m4a");
  });
});
