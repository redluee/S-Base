export const PHOTO_ID_PATTERN = "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$";
export const PHOTO_SHA_PATTERN = "^[0-9a-f]{64}$";

export const PHOTO_KINDS = ["image", "video"] as const;
export type PhotoKind = (typeof PHOTO_KINDS)[number];

export const PHOTO_SOURCES = ["web", "android", "guest", "import"] as const;
export type PhotoSource = (typeof PHOTO_SOURCES)[number];

export const PHOTO_ASSET_STATUSES = ["pending", "ready", "failed"] as const;
export type PhotoAssetStatus = (typeof PHOTO_ASSET_STATUSES)[number];

export const PHOTO_TAKEN_SOURCES = ["exif", "filename", "file", "manual"] as const;
export type PhotoTakenSource = (typeof PHOTO_TAKEN_SOURCES)[number];

export const PHOTO_EVENT_STATUSES = ["suggested", "confirmed", "dismissed"] as const;
export type PhotoEventStatus = (typeof PHOTO_EVENT_STATUSES)[number];

export const PHOTO_FACE_ASSIGNMENTS = ["none", "auto", "confirmed"] as const;
export type PhotoFaceAssignment = (typeof PHOTO_FACE_ASSIGNMENTS)[number];

export const PHOTO_JOB_TYPES = ["derive", "faces", "embed"] as const;
export type PhotoJobType = (typeof PHOTO_JOB_TYPES)[number];

export const PHOTO_JOB_STATUSES = ["queued", "running", "done", "failed"] as const;
export type PhotoJobStatus = (typeof PHOTO_JOB_STATUSES)[number];

export const PHOTO_VARIANTS = ["thumb", "screen", "video", "live", "original"] as const;
export type PhotoVariant = (typeof PHOTO_VARIANTS)[number];

export const PHOTO_COLORS = [
  { key: "rood", en: "red", hex: "#e5383b" },
  { key: "oranje", en: "orange", hex: "#f77f00" },
  { key: "geel", en: "yellow", hex: "#ffd60a" },
  { key: "groen", en: "green", hex: "#3a9d4f" },
  { key: "blauw", en: "blue", hex: "#2b7fff" },
  { key: "paars", en: "purple", hex: "#8b46d8" },
  { key: "roze", en: "pink", hex: "#ff70b5" },
  { key: "bruin", en: "brown", hex: "#8a5a34" },
  { key: "wit", en: "white", hex: "#ffffff" },
  { key: "zwart", en: "black", hex: "#1d1d1f" },
] as const;
export type PhotoColor = (typeof PHOTO_COLORS)[number]["key"];
export const PHOTO_COLOR_KEYS = PHOTO_COLORS.map((color) => color.key) as readonly PhotoColor[];

export const PHOTO_IMAGE_EXTENSIONS = [
  "jpg",
  "jpeg",
  "png",
  "webp",
  "gif",
  "heic",
  "heif",
  "avif",
  "bmp",
  "tif",
  "tiff",
  "dng",
];
export const PHOTO_VIDEO_EXTENSIONS = ["mp4", "mov", "m4v", "webm", "mkv", "3gp", "avi"];
export const PHOTO_EXTENSIONS = [...PHOTO_IMAGE_EXTENSIONS, ...PHOTO_VIDEO_EXTENSIONS];

export const PHOTO_TRASH_DAYS = 30;
export const PHOTO_CHUNK_BYTES = 8 * 1024 * 1024;
export const PHOTO_MAX_BYTES = 20 * 1024 * 1024 * 1024;
export const PHOTO_PAGE_MAX = 500;
export const PHOTO_BULK_MAX = 1000;
export const PHOTO_SHARE_DEFAULT_DAYS = 30;
export const PHOTO_PAIRING_MINUTES = 10;

export function photoExtension(name: string): string {
  const dot = name.lastIndexOf(".");
  return dot >= 0 ? name.slice(dot + 1).toLowerCase() : "";
}

export function photoKindOf(name: string): PhotoKind | null {
  const ext = photoExtension(name);
  if (PHOTO_IMAGE_EXTENSIONS.includes(ext)) return "image";
  return PHOTO_VIDEO_EXTENSIONS.includes(ext) ? "video" : null;
}

export function trashDaysLeft(deletedAt: string, now: Date = new Date()): number {
  const elapsed = Math.floor((now.getTime() - Date.parse(deletedAt)) / 86_400_000);
  return Math.max(0, PHOTO_TRASH_DAYS - elapsed);
}
