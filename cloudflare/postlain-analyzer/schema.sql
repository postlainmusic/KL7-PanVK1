CREATE TABLE IF NOT EXISTS reports (
 id INTEGER PRIMARY KEY AUTOINCREMENT,
 created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
 device TEXT NOT NULL,
 files_indexed INTEGER NOT NULL,
 bytes_indexed INTEGER NOT NULL,
 completed INTEGER NOT NULL,
 scan_mode TEXT NOT NULL,
 signatures TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS reports_created_idx ON reports(created_at DESC);
