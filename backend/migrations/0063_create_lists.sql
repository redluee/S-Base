CREATE TABLE IF NOT EXISTS lists (
  id TEXT PRIMARY KEY NOT NULL,
  user_id INTEGER NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
  kind TEXT NOT NULL CHECK (kind IN ('wishlist', 'checklist', 'collection')),
  style TEXT,
  name TEXT NOT NULL,
  color TEXT NOT NULL,
  icon TEXT NOT NULL DEFAULT 'folder',
  position REAL NOT NULL,
  created_at TEXT NOT NULL,
  deleted_at TEXT,
  CHECK ((kind = 'collection' AND style IN ('plain', 'quotes', 'stages', 'links')) OR (kind != 'collection' AND style IS NULL))
);
CREATE INDEX IF NOT EXISTS lists_user ON lists(user_id, deleted_at, position);
CREATE TABLE IF NOT EXISTS list_groups (
  id TEXT PRIMARY KEY NOT NULL,
  list_id TEXT NOT NULL REFERENCES lists(id) ON DELETE CASCADE,
  name TEXT NOT NULL,
  schedule TEXT NOT NULL DEFAULT 'always' CHECK (schedule IN ('always', 'daily', 'mon', 'tue', 'wed', 'thu', 'fri', 'sat', 'sun')),
  position REAL NOT NULL,
  deleted_at TEXT
);
CREATE INDEX IF NOT EXISTS list_groups_list ON list_groups(list_id, deleted_at, position);
CREATE TABLE IF NOT EXISTS list_items (
  id TEXT PRIMARY KEY NOT NULL,
  list_id TEXT NOT NULL REFERENCES lists(id) ON DELETE CASCADE,
  group_id TEXT REFERENCES list_groups(id) ON DELETE SET NULL,
  title TEXT NOT NULL,
  note TEXT NOT NULL DEFAULT '',
  author TEXT,
  url TEXT,
  price_cents INTEGER,
  price_max_cents INTEGER,
  status TEXT NOT NULL DEFAULT 'open' CHECK (status IN ('open', 'busy', 'done')),
  position REAL NOT NULL,
  image_file TEXT,
  done_at TEXT,
  created_at TEXT NOT NULL,
  deleted_at TEXT,
  CHECK ((price_cents IS NULL OR (price_cents >= 0 AND price_cents <= 100000000)) AND (price_max_cents IS NULL OR (price_cents IS NOT NULL AND price_max_cents >= price_cents AND price_max_cents <= 100000000)))
);
CREATE INDEX IF NOT EXISTS list_items_list ON list_items(list_id, deleted_at, position);
CREATE INDEX IF NOT EXISTS list_items_group ON list_items(group_id);
CREATE TABLE IF NOT EXISTS list_options (
  id TEXT PRIMARY KEY NOT NULL,
  item_id TEXT NOT NULL REFERENCES list_items(id) ON DELETE CASCADE,
  title TEXT NOT NULL,
  note TEXT NOT NULL DEFAULT '',
  url TEXT,
  price_cents INTEGER CHECK (price_cents IS NULL OR (price_cents >= 0 AND price_cents <= 100000000)),
  verdict TEXT NOT NULL DEFAULT 'open' CHECK (verdict IN ('open', 'chosen', 'rejected')),
  position REAL NOT NULL,
  image_file TEXT,
  deleted_at TEXT
);
CREATE INDEX IF NOT EXISTS list_options_item ON list_options(item_id, deleted_at, position);
CREATE TABLE IF NOT EXISTS list_runs (
  id TEXT PRIMARY KEY NOT NULL,
  list_id TEXT NOT NULL REFERENCES lists(id) ON DELETE CASCADE,
  title TEXT,
  note TEXT NOT NULL DEFAULT '',
  started_at TEXT NOT NULL,
  finished_at TEXT,
  snapshot TEXT,
  deleted_at TEXT
);
CREATE INDEX IF NOT EXISTS list_runs_list ON list_runs(list_id, finished_at);
CREATE UNIQUE INDEX IF NOT EXISTS list_runs_open ON list_runs(list_id) WHERE finished_at IS NULL AND deleted_at IS NULL;
CREATE TABLE IF NOT EXISTS list_checks (
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  run_id TEXT NOT NULL REFERENCES list_runs(id) ON DELETE CASCADE,
  item_id TEXT NOT NULL REFERENCES list_items(id) ON DELETE CASCADE,
  day TEXT NOT NULL DEFAULT '',
  checked_at TEXT NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS list_checks_unique ON list_checks(run_id, item_id, day);
INSERT OR IGNORE INTO modules (module_name, module_alias, description)
VALUES ('lists', 'Lijstjes', 'Lijstjes voor wensen, checklists en verzamelingen');
