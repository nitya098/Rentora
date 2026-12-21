-- Baseline migration.
-- Every schema change from here on is a new, numbered migration file; applied files are never edited.

-- Case-insensitive text, used later for emails so "Asha@x.com" and "asha@x.com" are the same user.
CREATE EXTENSION IF NOT EXISTS citext;
