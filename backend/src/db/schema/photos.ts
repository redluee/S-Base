import { index, integer, primaryKey, real, sqliteTable, text, uniqueIndex } from "drizzle-orm/sqlite-core";
import {
  PHOTO_ASSET_STATUSES,
  PHOTO_EVENT_STATUSES,
  PHOTO_FACE_ASSIGNMENTS,
  PHOTO_JOB_STATUSES,
  PHOTO_JOB_TYPES,
  PHOTO_KINDS,
  PHOTO_SOURCES,
  PHOTO_TAKEN_SOURCES,
} from "../../shared/photos";
import { users } from "./auth";

const owner = () =>
  integer("user_id")
    .notNull()
    .references(() => users.userId, { onDelete: "cascade" });

export const photoPlaces = sqliteTable(
  "photo_places",
  {
    id: text("id").primaryKey(),
    userId: owner(),
    name: text("name").notNull(),
    country: text("country"),
    lat: real("lat"),
    lon: real("lon"),
    custom: integer("custom", { mode: "boolean" }).notNull().default(false),
  },
  (table) => [index("photo_places_user").on(table.userId, table.name)],
);

export const photoEvents = sqliteTable(
  "photo_events",
  {
    id: text("id").primaryKey(),
    userId: owner(),
    title: text("title").notNull(),
    titleByUser: integer("title_by_user", { mode: "boolean" }).notNull().default(false),
    status: text("status", { enum: PHOTO_EVENT_STATUSES }).notNull().default("suggested"),
    startAt: text("start_at").notNull(),
    endAt: text("end_at").notNull(),
    coverId: text("cover_id"),
    createdAt: text("created_at").notNull(),
  },
  (table) => [index("photo_events_user").on(table.userId, table.status, table.endAt)],
);

export const photoShares = sqliteTable(
  "photo_shares",
  {
    id: text("id").primaryKey(),
    userId: owner(),
    eventId: text("event_id")
      .notNull()
      .references(() => photoEvents.id, { onDelete: "cascade" }),
    token: text("token").notNull().unique(),
    allowUpload: integer("allow_upload", { mode: "boolean" }).notNull().default(true),
    allowDownload: integer("allow_download", { mode: "boolean" }).notNull().default(true),
    expiresAt: text("expires_at"),
    revokedAt: text("revoked_at"),
    createdAt: text("created_at").notNull(),
  },
  (table) => [index("photo_shares_event").on(table.eventId)],
);

export const photoAssets = sqliteTable(
  "photo_assets",
  {
    id: text("id").primaryKey(),
    userId: owner(),
    sha256: text("sha256").notNull(),
    size: integer("size").notNull(),
    kind: text("kind", { enum: PHOTO_KINDS }).notNull(),
    ext: text("ext").notNull(),
    originalName: text("original_name").notNull(),
    path: text("path").notNull(),
    status: text("status", { enum: PHOTO_ASSET_STATUSES }).notNull().default("pending"),
    source: text("source", { enum: PHOTO_SOURCES }).notNull(),
    folder: text("folder"),
    takenAt: text("taken_at").notNull(),
    takenSource: text("taken_source", { enum: PHOTO_TAKEN_SOURCES }).notNull(),
    width: integer("width"),
    height: integer("height"),
    durationMs: integer("duration_ms"),
    camera: text("camera"),
    lat: real("lat"),
    lon: real("lon"),
    placeId: text("place_id").references(() => photoPlaces.id, { onDelete: "set null" }),
    placeByUser: integer("place_by_user", { mode: "boolean" }).notNull().default(false),
    eventId: text("event_id").references(() => photoEvents.id, { onDelete: "set null" }),
    eventByUser: integer("event_by_user", { mode: "boolean" }).notNull().default(false),
    favorite: integer("favorite", { mode: "boolean" }).notNull().default(false),
    tint: text("tint"),
    colors: text("colors", { mode: "json" }).$type<string[]>().notNull().default([]),
    labels: text("labels", { mode: "json" }).$type<{ nl: string; en: string }[]>().notNull().default([]),
    contentId: text("content_id"),
    liveVideoId: text("live_video_id"),
    hiddenByLive: integer("hidden_by_live", { mode: "boolean" }).notNull().default(false),
    hasLive: integer("has_live", { mode: "boolean" }).notNull().default(false),
    guestName: text("guest_name"),
    shareId: text("share_id").references(() => photoShares.id, { onDelete: "set null" }),
    createdAt: text("created_at").notNull(),
    deletedAt: text("deleted_at"),
  },
  (table) => [
    uniqueIndex("photo_assets_user_sha").on(table.userId, table.sha256),
    index("photo_assets_timeline").on(table.userId, table.deletedAt, table.takenAt, table.id),
    index("photo_assets_event").on(table.eventId, table.takenAt),
    index("photo_assets_place").on(table.placeId),
    index("photo_assets_content").on(table.userId, table.contentId),
  ],
);

export const photoTombstones = sqliteTable(
  "photo_tombstones",
  { userId: owner(), sha256: text("sha256").notNull(), deletedAt: text("deleted_at").notNull() },
  (table) => [primaryKey({ columns: [table.userId, table.sha256] })],
);

export const photoPeople = sqliteTable(
  "photo_people",
  {
    id: text("id").primaryKey(),
    userId: owner(),
    name: text("name"),
    coverFaceId: text("cover_face_id"),
    hidden: integer("hidden", { mode: "boolean" }).notNull().default(false),
    createdAt: text("created_at").notNull(),
  },
  (table) => [index("photo_people_user").on(table.userId)],
);

export const photoFaces = sqliteTable(
  "photo_faces",
  {
    id: text("id").primaryKey(),
    assetId: text("asset_id")
      .notNull()
      .references(() => photoAssets.id, { onDelete: "cascade" }),
    personId: text("person_id").references(() => photoPeople.id, { onDelete: "set null" }),
    assignment: text("assignment", { enum: PHOTO_FACE_ASSIGNMENTS }).notNull().default("none"),
    x: real("x").notNull(),
    y: real("y").notNull(),
    w: real("w").notNull(),
    h: real("h").notNull(),
    score: real("score").notNull(),
    quality: real("quality").notNull(),
  },
  (table) => [index("photo_faces_asset").on(table.assetId), index("photo_faces_person").on(table.personId)],
);

export const photoFaceRejections = sqliteTable(
  "photo_face_rejections",
  {
    faceId: text("face_id")
      .notNull()
      .references(() => photoFaces.id, { onDelete: "cascade" }),
    personId: text("person_id")
      .notNull()
      .references(() => photoPeople.id, { onDelete: "cascade" }),
  },
  (table) => [primaryKey({ columns: [table.faceId, table.personId] })],
);

export const photoJobs = sqliteTable(
  "photo_jobs",
  {
    id: text("id").primaryKey(),
    assetId: text("asset_id")
      .notNull()
      .references(() => photoAssets.id, { onDelete: "cascade" }),
    type: text("type", { enum: PHOTO_JOB_TYPES }).notNull(),
    status: text("status", { enum: PHOTO_JOB_STATUSES }).notNull().default("queued"),
    priority: integer("priority").notNull().default(0),
    attempts: integer("attempts").notNull().default(0),
    error: text("error"),
    lockedUntil: text("locked_until"),
    createdAt: text("created_at").notNull(),
  },
  (table) => [
    uniqueIndex("photo_jobs_asset_type").on(table.assetId, table.type),
    index("photo_jobs_queue").on(table.status, table.priority, table.createdAt),
  ],
);

export const photoDevices = sqliteTable(
  "photo_devices",
  {
    id: text("id").primaryKey(),
    userId: owner(),
    name: text("name").notNull(),
    tokenHash: text("token_hash").notNull().unique(),
    createdAt: text("created_at").notNull(),
    lastSeenAt: text("last_seen_at"),
  },
  (table) => [index("photo_devices_user").on(table.userId)],
);

export const photoPairings = sqliteTable("photo_pairings", {
  codeHash: text("code_hash").primaryKey(),
  userId: owner(),
  expiresAt: text("expires_at").notNull(),
});

export const photoUploads = sqliteTable(
  "photo_uploads",
  {
    id: text("id").primaryKey(),
    userId: owner(),
    name: text("name").notNull(),
    size: integer("size").notNull(),
    sha256: text("sha256"),
    modifiedAt: text("modified_at"),
    folder: text("folder"),
    source: text("source", { enum: PHOTO_SOURCES }).notNull(),
    eventId: text("event_id"),
    shareId: text("share_id"),
    guestName: text("guest_name"),
    createdAt: text("created_at").notNull(),
  },
  (table) => [index("photo_uploads_created").on(table.createdAt)],
);
