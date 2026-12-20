CREATE TABLE IF NOT EXISTS notes_items (
  id TEXT PRIMARY KEY NOT NULL,
  user_id INTEGER NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
  type TEXT NOT NULL,
  revision INTEGER NOT NULL,
  seq INTEGER NOT NULL,
  context TEXT,
  subcategory TEXT,
  private INTEGER NOT NULL DEFAULT 0 CHECK (private IN (0, 1)),
  conflict INTEGER NOT NULL DEFAULT 0 CHECK (conflict IN (0, 1)),
  archived_at INTEGER,
  deleted_at INTEGER,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  data TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS notes_items_user_seq ON notes_items(user_id, seq);
CREATE INDEX IF NOT EXISTS notes_items_user_type ON notes_items(user_id, type);
CREATE TABLE IF NOT EXISTS notes_versions (
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  item_id TEXT NOT NULL REFERENCES notes_items(id) ON DELETE CASCADE,
  user_id INTEGER NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
  revision INTEGER NOT NULL,
  base_revision INTEGER NOT NULL,
  device_id TEXT NOT NULL,
  conflict INTEGER NOT NULL DEFAULT 0 CHECK (conflict IN (0, 1)),
  snapshot TEXT NOT NULL,
  created_at INTEGER NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS notes_versions_item_revision ON notes_versions(item_id, revision);
CREATE TABLE IF NOT EXISTS notes_changes (
  seq INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  user_id INTEGER NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
  item_id TEXT NOT NULL,
  created_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS notes_files (
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  user_id INTEGER NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
  hash TEXT NOT NULL,
  url TEXT NOT NULL,
  name TEXT,
  mime TEXT,
  size INTEGER NOT NULL,
  created_at INTEGER NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS notes_files_user_hash ON notes_files(user_id, hash);
CREATE TABLE IF NOT EXISTS notes_import_sources (
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  user_id INTEGER NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
  source TEXT NOT NULL,
  source_id TEXT NOT NULL,
  item_id TEXT NOT NULL,
  created_at INTEGER NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS notes_import_sources_key ON notes_import_sources(user_id, source, source_id);
CREATE VIRTUAL TABLE IF NOT EXISTS notes_fts USING fts5(
  item_id UNINDEXED,
  user_id UNINDEXED,
  title,
  body,
  tokenize = "unicode61 remove_diacritics 2"
);
