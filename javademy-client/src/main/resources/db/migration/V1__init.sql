-- JavaDemy, lokalna baza klienta (SQLite), wersja 1.
-- Tabele synchronizowane mają wspólne kolumny: id (UUID), user_id, updated_at (ms, zegar klienta),
-- device_id, deleted (tombstone) oraz dirty (1 = zmiana czeka na wysłanie na serwer).

CREATE TABLE app_meta (
    key   TEXT PRIMARY KEY,
    value TEXT NOT NULL
);

CREATE TABLE local_account (
    user_id              TEXT PRIMARY KEY,
    email                TEXT NOT NULL COLLATE NOCASE UNIQUE,
    display_name         TEXT NOT NULL,
    offline_verifier     BLOB,
    salt                 BLOB,
    iterations           INTEGER CHECK (iterations IS NULL OR iterations > 0),
    legacy_password_hash TEXT,
    access_token         TEXT,
    refresh_token        TEXT,
    last_sync_cursor     INTEGER NOT NULL DEFAULT 0 CHECK (last_sync_cursor >= 0),
    created_at           INTEGER NOT NULL
);

CREATE TABLE attempt (
    id             TEXT PRIMARY KEY,
    user_id        TEXT NOT NULL REFERENCES local_account (user_id) ON DELETE CASCADE,
    updated_at     INTEGER NOT NULL,
    device_id      TEXT NOT NULL,
    deleted        INTEGER NOT NULL DEFAULT 0 CHECK (deleted IN (0, 1)),
    dirty          INTEGER NOT NULL DEFAULT 1 CHECK (dirty IN (0, 1)),
    exercise_id    TEXT NOT NULL,
    kind           TEXT NOT NULL CHECK (kind IN ('QUIZ', 'CODE')),
    correct        INTEGER NOT NULL CHECK (correct IN (0, 1)),
    answer         TEXT,
    error_findings TEXT NOT NULL DEFAULT '[]',
    duration_ms    INTEGER CHECK (duration_ms IS NULL OR duration_ms >= 0),
    created_at     INTEGER NOT NULL
);
CREATE INDEX idx_attempt_user_created ON attempt (user_id, created_at);
CREATE INDEX idx_attempt_user_exercise ON attempt (user_id, exercise_id);
CREATE INDEX idx_attempt_dirty ON attempt (user_id) WHERE dirty = 1;

CREATE TABLE lesson_progress (
    id         TEXT PRIMARY KEY,
    user_id    TEXT NOT NULL REFERENCES local_account (user_id) ON DELETE CASCADE,
    updated_at INTEGER NOT NULL,
    device_id  TEXT NOT NULL,
    deleted    INTEGER NOT NULL DEFAULT 0 CHECK (deleted IN (0, 1)),
    dirty      INTEGER NOT NULL DEFAULT 1 CHECK (dirty IN (0, 1)),
    section_id TEXT NOT NULL,
    completed  INTEGER NOT NULL DEFAULT 0 CHECK (completed IN (0, 1)),
    quiz_score REAL CHECK (quiz_score IS NULL OR (quiz_score >= 0 AND quiz_score <= 1)),
    UNIQUE (user_id, section_id)
);
CREATE INDEX idx_lesson_progress_dirty ON lesson_progress (user_id) WHERE dirty = 1;

CREATE TABLE flashcard_state (
    id             TEXT PRIMARY KEY,
    user_id        TEXT NOT NULL REFERENCES local_account (user_id) ON DELETE CASCADE,
    updated_at     INTEGER NOT NULL,
    device_id      TEXT NOT NULL,
    deleted        INTEGER NOT NULL DEFAULT 0 CHECK (deleted IN (0, 1)),
    dirty          INTEGER NOT NULL DEFAULT 1 CHECK (dirty IN (0, 1)),
    card_id        TEXT NOT NULL,
    easiness       REAL NOT NULL DEFAULT 2.5 CHECK (easiness >= 1.3),
    interval_days  INTEGER NOT NULL DEFAULT 0 CHECK (interval_days >= 0),
    repetitions    INTEGER NOT NULL DEFAULT 0 CHECK (repetitions >= 0),
    due_date       TEXT NOT NULL,
    last_review_at INTEGER,
    UNIQUE (user_id, card_id)
);
CREATE INDEX idx_flashcard_state_due ON flashcard_state (user_id, due_date);
CREATE INDEX idx_flashcard_state_dirty ON flashcard_state (user_id) WHERE dirty = 1;

CREATE TABLE note (
    id         TEXT PRIMARY KEY,
    user_id    TEXT NOT NULL REFERENCES local_account (user_id) ON DELETE CASCADE,
    updated_at INTEGER NOT NULL,
    device_id  TEXT NOT NULL,
    deleted    INTEGER NOT NULL DEFAULT 0 CHECK (deleted IN (0, 1)),
    dirty      INTEGER NOT NULL DEFAULT 1 CHECK (dirty IN (0, 1)),
    lesson_id  TEXT,
    title      TEXT NOT NULL,
    body       TEXT NOT NULL DEFAULT ''
);
CREATE INDEX idx_note_dirty ON note (user_id) WHERE dirty = 1;

CREATE TABLE favorite (
    id          TEXT PRIMARY KEY,
    user_id     TEXT NOT NULL REFERENCES local_account (user_id) ON DELETE CASCADE,
    updated_at  INTEGER NOT NULL,
    device_id   TEXT NOT NULL,
    deleted     INTEGER NOT NULL DEFAULT 0 CHECK (deleted IN (0, 1)),
    dirty       INTEGER NOT NULL DEFAULT 1 CHECK (dirty IN (0, 1)),
    exercise_id TEXT NOT NULL,
    UNIQUE (user_id, exercise_id)
);
CREATE INDEX idx_favorite_dirty ON favorite (user_id) WHERE dirty = 1;

CREATE TABLE setting (
    id         TEXT PRIMARY KEY,
    user_id    TEXT NOT NULL REFERENCES local_account (user_id) ON DELETE CASCADE,
    updated_at INTEGER NOT NULL,
    device_id  TEXT NOT NULL,
    deleted    INTEGER NOT NULL DEFAULT 0 CHECK (deleted IN (0, 1)),
    dirty      INTEGER NOT NULL DEFAULT 1 CHECK (dirty IN (0, 1)),
    key        TEXT NOT NULL,
    value      TEXT NOT NULL,
    UNIQUE (user_id, key)
);
CREATE INDEX idx_setting_dirty ON setting (user_id) WHERE dirty = 1;
