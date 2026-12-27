# Data model

PostgreSQL stores the match records and delivery history. The main relationships are shown below. See the [schema report](database-schema-report.md) for columns and foreign keys.

```mermaid
erDiagram
    TEAMS ||--o{ TEAM_PLAYERS : has
    PLAYERS ||--o{ TEAM_PLAYERS : belongs_to
    MATCHES ||--o{ MATCH_TEAMS : contains
    TEAMS ||--o{ MATCH_TEAMS : participates
    MATCH_TEAMS ||--o{ MATCH_SQUADS : selects
    PLAYERS ||--o{ MATCH_SQUADS : selected
    MATCHES ||--o{ INNINGS : contains
    INNINGS ||--o{ OVERS : contains
    FAN_CHAT_MESSAGES ||--o{ FAN_CHAT_PUBLICATIONS : publishes
    PREDICTION_WINDOWS ||--o{ PREDICTIONS : scores
    BALLS ||--o{ BALL_COMMENTARIES : has
```

Team membership is separate from the match squad, which preserves the playing XI for a fixture. The `live_ball` log supplies the sequence cursor for replay. Prediction windows hold the over and its result, while predictions hold each fan's pick. Chat publications identify approved messages. Some JDBC tables use scalar IDs rather than database foreign keys, as described in the schema report.
