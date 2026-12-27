package com.AccioJob.krikBuzz.matchqa;

import java.util.Locale;
import java.util.regex.Pattern;

/** Compact facts for the model. The full snapshot remains available to select from. */
final class MatchPromptContext {
    private MatchPromptContext() {}

    private static final Pattern SCORE_ONLY = Pattern.compile("\\b(score|scoreboard|total|run rate|overs|venue|toss|format|status|winner|won|winning|lead|ahead)\\b");
    private static final Pattern PLAYER = Pattern.compile("\\b(player|batter|batsman|batsmen|batting|runs|scored|boundary|boundaries|fours|sixes|highest|most|bowler|bowling|wickets|wicket|figures|strike rate|economy)\\b");
    private static final Pattern SQUAD = Pattern.compile("\\b(squad|xi|lineup|line-up|playing|roster|captain|team members)\\b");
    private static final Pattern RECENT = Pattern.compile("\\b(last|recent|previous|happened|delivery|deliveries|ball-by-ball|over \\d+|ball \\d+)\\b");
    private static final Pattern BATTING = Pattern.compile("\\b(batter|batsman|batsmen|batting|scored|fours|sixes|strike rate|most runs|highest score)\\b");
    private static final Pattern BOWLING = Pattern.compile("\\b(bowler|bowling|wicket|wickets|figures|economy|conceded)\\b");

    static String compact(MatchContextService.Context context, String question) {
        String q = question.toLowerCase(Locale.ROOT);
        boolean recent = RECENT.matcher(q).find();
        boolean squad = SQUAD.matcher(q).find() || context.innings().isEmpty();
        boolean namedPlayer = context.teams().stream().flatMap(t -> t.playingXi().stream())
                .anyMatch(name -> mentionsName(q, name));
        boolean player = PLAYER.matcher(q).find() || namedPlayer;
        boolean batting = BATTING.matcher(q).find();
        boolean bowling = BOWLING.matcher(q).find();
        // Unknown question types retain scorecards for broader match questions.
        boolean scoreOnly = SCORE_ONLY.matcher(q).find() && !player && !squad && !recent;
        StringBuilder out = new StringBuilder();
        out.append("Match: ").append(context.match()).append("; ").append(context.format())
                .append("; ").append(context.status()).append("; venue=").append(context.venue() == null ? "unknown" : context.venue())
                .append("; toss=").append(context.toss()).append('\n');
        for (var team : context.teams()) {
            out.append("Team: ").append(team.name());
            if (squad) out.append("; XI: ").append(String.join(", ", team.playingXi()));
            else if (namedPlayer) {
                var matches = team.playingXi().stream().filter(name -> mentionsName(q, name)).toList();
                if (!matches.isEmpty()) out.append("; named XI: ").append(String.join(", ", matches));
            }
            out.append('\n');
        }
        for (var innings : context.innings()) {
            out.append("Innings ").append(innings.number()).append(": ").append(innings.battingTeam())
                    .append(" vs ").append(innings.bowlingTeam()).append(' ')
                    .append(innings.runs()).append('/').append(innings.wickets())
                    .append(", legal balls=").append(innings.legalBalls()).append('\n');
            if (!scoreOnly && (!squad || player) && (!recent || player)) {
                if (batting || !bowling) {
                    out.append("Bat (runs/balls, out=*): ");
                    for (var b : innings.batting()) out.append(b.name()).append(' ').append(b.runs())
                            .append('/').append(b.balls()).append(b.dismissed() ? "*" : "").append("; ");
                    out.append('\n');
                }
                if (bowling || !batting) {
                    out.append("Bowl (runs/legal balls/wickets): ");
                    for (var b : innings.bowling()) out.append(b.name()).append(' ').append(b.runs())
                            .append('/').append(b.legalBalls()).append('/').append(b.wickets()).append("; ");
                    out.append('\n');
                }
            }
        }
        if (recent) {
            out.append("Recent (innings over.delivery batter/bowler runs; W=wicket, E=extra):\n");
            for (var b : context.recent()) out.append(b.innings()).append(' ').append(b.over()).append('.')
                    .append(b.delivery()).append(' ').append(b.batter()).append('/').append(b.bowler()).append(' ')
                    .append(b.runs()).append(b.wicket() ? " W" : "").append(b.legal() ? "" : " E").append('\n');
        }
        return out.toString();
    }

    private static boolean mentionsName(String question, String name) {
        if (name == null || name.isBlank()) return false;
        String[] parts = name.toLowerCase(Locale.ROOT).split("\\s+");
        String last = parts[parts.length - 1];
        return question.contains(name.toLowerCase(Locale.ROOT)) ||
                (last.length() >= 4 && Pattern.compile("\\b" + Pattern.quote(last) + "\\b").matcher(question).find());
    }
}
