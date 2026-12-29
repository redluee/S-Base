CREATE TABLE IF NOT EXISTS sport_activities (
  activity_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  user_id INTEGER NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
  date TEXT NOT NULL,
  sport TEXT NOT NULL,
  created_at TEXT DEFAULT CURRENT_TIMESTAMP NOT NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS sport_activities_day ON sport_activities (user_id, date, sport);
