# Database schema report

## Files and execution

The fresh schema is defined in `src/main/resources/db/migration/V1__initial_schema.sql` under the backend. Flyway is the sole schema initializer. The redundant root `schema.sql` has been removed.

Hibernate validates the resulting schema. Spring SQL initialization and Flyway automatic baselining are disabled. Once V1 has been applied, leave it unchanged and add new versioned migrations for subsequent changes.
## Entity mapping and tables

| Java entity | Table |
| --- | --- |
| User | users |
| Player | players |
| Team | teams |
| TeamPlayer | team_players |
| Match | matches |
| MatchTeam | match_teams |
| MatchSquad | match_squads |
| Innings | innings |
| Over | overs |
| FanChatMessage | fan_chat_messages |
| FanChatPublication | fan_chat_publications |
| PredictionWindow | prediction_windows |
| Prediction | predictions |

Additional JDBC-managed tables are `live_ball`, `balls`, `ball_commentaries`, `match_scorecards`, `commentary_jobs`, `match_question_quota`, and `innings_summary_jobs`. The embeddable MatchTeamId is not an entity and is not used as the MatchTeam primary key.

## Foreign keys

Each arrow points from the referencing column to the referenced key.

- team_players.team_id → teams.id
- team_players.player_id → players.id
- matches.toss_winner_team_id → teams.id
- match_teams.match_id → matches.id
- match_teams.team_id → teams.id
- match_squads.(match_id, team_id) → match_teams.(match_id, team_id)
- match_squads.player_id → players.id
- innings.match_id → matches.id
- innings.batting_team_id and bowling_team_id → teams.id
- innings.striker_id, non_striker_id and current_bowler_id → players.id
- overs.innings_id → innings.id
- overs.bowler_id → players.id
- fan_chat_publications.message_id → fan_chat_messages.id
- predictions.window_id → prediction_windows.id
- ball_commentaries.ball_id → balls.id
- commentary_jobs.seq → live_ball.seq

The last two are JDBC table relationships. Other ID-valued fields in JDBC tables and scalar entity fields remain scalar columns, including chat and prediction user IDs and match IDs. No additional foreign keys are inferred for those fields. The inverse collections on Match and Team do not create additional tables. MatchSquad owns the composite reference to the unique match/team pair. No circular dependencies occur.

## Mapping decisions

- Long generated IDs use PostgreSQL identity columns. Match IDs are assigned strings of length 50.
- String-mapped enums use varchar. Prediction.bucket uses RunBucketConverter and stores 0-5, 6-10 or 11+. PredictionWindow.actualBucket uses enum names LOW, MEDIUM or HIGH.
- Instants and OffsetDateTime use timestamptz, dates use date. The JDBC scoring timestamps retain timestamp without time zone from the previous script and are written using JDBC Timestamp. Epoch values use bigint.
- Unnamed columns assume Spring Boot's default physical naming strategy. No PostgreSQL native enum types are required. Database defaults are included where explicitly mapped, plus the existing JDBC job defaults. Java builder defaults and lifecycle callbacks are not generally SQL defaults.
- No extra check constraints are inferred from Java enum definitions. Existing application migration runners may reconcile legacy columns on startup; they are unchanged.

## Differences from previous initialization

The previous root schema contained only the seven JDBC tables and used IF NOT EXISTS. The new schema adds all 13 entity tables, mapped constraints, relationship indexes and JDBC lookup indexes. It uses plain CREATE TABLE so mismatches fail visibly. It also adds references for commentary jobs and ball commentary and a unique match/team key for the squad reference. The separate docs/match-setup-migration.sql adds columns to existing tables and is unnecessary on a fresh database. The Java startup reconciliation runners remain in place.

## Existing Neon database

1. Take a recoverable backup or create a separate Neon branch before any changes. Keep the original branch unchanged.
2. Inspect the branch's tables, columns, constraints, data and Flyway history. Compare them with the fresh schema. Do not run V1 directly against a populated schema.
3. If the database has no Flyway history, prepare and review an explicit baseline and reconciliation plan on the branch. Baseline only at a version whose schema has been established. The fresh V1 is not an upgrade script.
4. Write incremental versioned migrations for differences, including data backfills before adding required constraints. Check duplicates and orphan IDs before introducing unique keys and foreign keys. Test with representative existing data and Hibernate validation.
5. Verify row counts, application behavior and migration history on the branch. Schedule the reviewed migration and recovery plan before applying it to the intended database.

For a genuinely empty database, point the application at it and let Flyway apply V1. Apply migrations through Flyway so the history is recorded.

## Verification

All 13 entity definitions, their fields and association annotations, the enum definitions and converter were compared with the SQL. The script was executed successfully in a disposable local PostgreSQL 17 container with stop-on-error and a single transaction. It created 20 tables. No Neon connection was made. Hibernate startup validation and an existing-data migration were not tested.
