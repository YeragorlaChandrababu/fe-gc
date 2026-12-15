# Room Schema v1 Inventory

**Source:** `app/src/main/java/com/fegc/gullycricket/data/local/CricketDatabase.kt`  
**Export:** `app/schemas/com.fegc.gullycricket.data.local.CricketDatabase/1.json`  
**Database version:** 1  
**Audit basis:** merged main commit `6afb80d2fb53014c692747b44bbc838b6173f42f`

This is the concrete local Room schema observed in source and the exported Room schema. It is not a description of the deployed Firestore schema.

## Tables

### `matches`
- Primary key: `id` (String).
- Columns: `homeTeam`, `awayTeam`, nullable `homeTeamId`, nullable `awayTeamId`, nullable `tournamentId`, `oversLimit`, `wicketLimit`, `venue`, `ballType`, `tossWinner`, `tossDecision`, `currentInningsNumber`, `createdAt`.
- Foreign keys: home and away team IDs reference `teams.id`; tournament ID references `tournaments.id`. All use `SET NULL` on parent deletion.
- Indexes: `homeTeamId`, `awayTeamId`, `tournamentId`.

### `innings`
- Composite primary key: `(matchId, number)`.
- Columns: `battingTeam`, `striker`, `nonStriker`, `openingBowler`, nullable `target`.
- Index: `matchId`.
- No declared foreign key to `matches`.

### `match_actions`
- Composite primary key: `(matchId, inningsNumber, sequence)`.
- Columns: `actionType`, `runsOffBat` (default 0), nullable `extraType`, `extraRuns` (default 0), nullable `dismissal`, nullable `dismissedBatter`, nullable `batterName`, nullable `batterEnd`, nullable `bowlerName`.
- Index: `matchId`.
- No declared foreign key to `matches` or `innings`.
- Stores the replayable action stream used to reconstruct innings state.

### `teams`
- Primary key: `id`.
- Columns: `name`, `location`, `colorHex`, nullable `captainId`, nullable `viceCaptainId`, `createdAt`.
- Unique index: `name`.

### `players`
- Primary key: `id`.
- Columns: `teamId`, `name`, `nickname`, nullable `jerseyNumber`, `battingStyle`, `bowlingStyle`, `role`.
- Foreign key: `teamId` references `teams.id`, cascade on team deletion.
- Indexes: `teamId`; unique composite `(teamId, jerseyNumber)`.

### `tournaments`
- Primary key: `id`.
- Columns: `name`, `createdAt`.
- Unique index: `name`.

### `tournament_teams`
- Composite primary key: `(tournamentId, teamId)`.
- Foreign keys: tournament and team references, both cascade on parent deletion.
- Index: `teamId`.

## DAO observations

- Match observation uses Room relations to load innings and actions with match records.
- Match action history is queried by match and innings, ordered by sequence.
- Undo deletes actions from the most recent ball sequence onward, including later selection actions in that innings.
- Match creation and action recording use Room transactions in the repository.
- Team and tournament observation also use Room relation transactions.

## Risks to address before schema changes

1. `innings` and `match_actions` have no declared foreign keys to their parent match/innings. Orphan prevention currently depends on repository behavior.
2. Deleting a match is not protected by database-level cascade for its innings/actions.
3. `match_actions.actionType`, `extraType`, `dismissal` and selection fields are strings; malformed/unknown values can fail during replay.
4. The unique nullable `(teamId, jerseyNumber)` index should be tested with multiple null jersey numbers on the supported SQLite versions.
5. Team/tournament names are unique by database index; UI normalization/case handling should be aligned with the actual SQLite collation.
6. Match action rows do not include a durable event UUID, server acknowledgement, idempotency key or correction metadata.
7. Existing version 1 schema JSON must remain committed and be used as the migration baseline.

## Migration policy

- Do not add a new column/table or foreign key in this scoring-hardening change.
- Before incrementing Room version, export and commit the next schema JSON.
- Write explicit migrations and instrumented migration tests from version 1.
- Preserve existing IDs, action ordering, and match replay semantics.
- Avoid destructive migration fallback for user-created matches.
- Test deletion, restore, undo and replay with populated version-1 fixtures.
