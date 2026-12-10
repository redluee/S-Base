CREATE TABLE IF NOT EXISTS movie_entries (
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  user_id INTEGER NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
  tconst TEXT NOT NULL,
  title TEXT NOT NULL,
  year INTEGER,
  rating INTEGER CHECK (rating IS NULL OR rating BETWEEN 1 AND 5),
  on_watchlist INTEGER NOT NULL DEFAULT 0 CHECK (on_watchlist IN (0, 1)),
  watchlist_added_at INTEGER,
  dismissed_at INTEGER,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS movie_entries_user_tconst ON movie_entries(user_id, tconst);
CREATE INDEX IF NOT EXISTS movie_entries_user ON movie_entries(user_id);
CREATE TABLE IF NOT EXISTS movie_watches (
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  entry_id INTEGER NOT NULL REFERENCES movie_entries(id) ON DELETE CASCADE,
  watched_on TEXT,
  note TEXT CHECK (note IS NULL OR length(note) <= 500),
  created_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS movie_watches_entry ON movie_watches(entry_id);
