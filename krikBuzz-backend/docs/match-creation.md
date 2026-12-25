# Match creation

The PostgreSQL tables are in `public`. The mappings use the generated
`match_teams.id` and the existing `is_wicket_keeper` column. The composite
match/team foreign key on squads remains in use.

Review and run `docs/match-setup-migration.sql` manually before starting the
application. It adds the missing toss, overs limit, current innings number,
opening player and over bowler columns. Existing rows remain nullable. No
migration was executed. If columns already exist, inspect their types and
constraints because `IF NOT EXISTS` does not verify them.

Hibernate now validates the schema at startup, reporting missing mappings
without changing tables automatically.

## Flow

1. Setup loads teams and active memberships, shuffles the teams and searches for a viable pair.
2. Selection reserves a keeper and bowler for each side, chooses 11 distinct players per team and selects a captain.
3. Team setup creates an upcoming T20 match, two match teams and 22 playing-XI entries.
4. The toss selects a participating team and a BAT or BOWL decision.
5. Innings initialization selects distinct opening players and a role-qualified bowler, then creates the first innings and over in NOT_STARTED status.
6. The orchestrator returns a DTO with teams, squads, toss and opening players.

All writes run in the orchestrator's transaction. An exception rolls back the
match, squads, innings and over together. No deliveries or progression are performed.

## Try it

After applying the reviewed migration, load at least two eligible teams with
active player memberships. Each needs 11 distinct players, a WICKET_KEEPER and
a BOWLER or ALL_ROUNDER. Selected sides cannot share players.

Send a POST request with no body to `/krikbuzz/api/matches/simulate` on the
application's host and port. The context path is set in application.properties.
Use the application's normal credentials if required. Each successful call
creates a new match.

Run ` .\mvnw.cmd test` on Windows. Tests use an isolated H2 database and include
rollback verification. PostgreSQL migration execution and end-to-end testing
against PostgreSQL remain to be performed.

## Assumptions

The role enum identifies keepers and bowlers. Any playing-XI member can open
the batting, since no batting order is stored. Viable pairs are searched in
randomized order without guaranteeing uniform sampling. The first selected
team is home. Match names use team short names, and venue and start time remain
unset. Match IDs are UUID strings.

## Files

Created entities and enums: `Innings`, `Over`, `InningsStatus`, `OverStatus`,
`TossDecision`.

Created repositories: `TeamRepository`, `TeamPlayerRepository`,
`MatchTeamRepository`, `MatchSquadRepository`, `InningsRepository`,
`OverRepository`.

Created match components: `SetupData`, `MatchCreationResponse`,
`MatchSetupException`, `MatchExceptionHandler`, `TeamSelectionService`,
`TossService`, `InningsService`.

Created tests: `MatchSetupServiceTest`, `TeamSelectionServiceTest`,
`TossAndInningsTest`, `MatchCreationIntegrationTest`, and the test profile
properties. The migration and this guide are in `docs`.

Modified `Match`, `MatchTeam`, `MatchSquad`, `Team`, `TeamPlayer`,
`MatchRepository`, `MatchSetupService`, `TeamSetupService`, `Orchestrator`,
`MatchController`, `KrikBuzzApplicationTests`, `pom.xml`, and
`application.properties`. The previous controller contained only a placeholder
start-match response and was replaced with the simulation endpoint.
