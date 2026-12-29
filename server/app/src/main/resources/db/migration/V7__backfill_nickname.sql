-- New accounts default their display name to the username. Backfill legacy
-- accounts whose nickname is null or whitespace-only without overwriting an
-- existing one.
UPDATE users
SET nickname = username
WHERE nickname IS NULL OR REGEXP_REPLACE(nickname, '^\s+$', '') = '';
