import { dirname, join } from "path";

const REPO_ROOT = join(import.meta.dir, "../../..");

export const DB_PATH = process.env.DB_PATH || join(REPO_ROOT, "sbase.db");
export const MOVIES_CATALOG_PATH = process.env.MOVIES_CATALOG_PATH || join(REPO_ROOT, "movies-catalog.db");
export const IN_MEMORY_DB = DB_PATH === ":memory:";
export const UPLOADS_DIR = process.env.UPLOADS_DIR || join(import.meta.dir, "../../uploads");
export const PHOTOS_DIR = process.env.PHOTOS_DIR || join(REPO_ROOT, "backend/photos");
export const PHOTOS_DIR_IS_DEFAULT = !process.env.PHOTOS_DIR;
export const PHOTOS_CACHE_DIR = process.env.PHOTOS_CACHE_DIR || join(REPO_ROOT, "backend/photos-cache");
export const PHOTOS_INDEX_PATH = process.env.PHOTOS_INDEX_PATH || join(REPO_ROOT, "photos-index.db");
export const BACKUP_DIR = process.env.BACKUP_DIR || join(dirname(DB_PATH), "backups");
