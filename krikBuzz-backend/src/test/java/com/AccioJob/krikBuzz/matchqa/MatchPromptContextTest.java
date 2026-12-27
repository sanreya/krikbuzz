package com.AccioJob.krikBuzz.matchqa;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class MatchPromptContextTest {
    private final MatchContextService.Context context = new MatchContextService.Context(
            "A vs B", "T20", "Ground", "LIVE", "A chose BAT",
            List.of(new MatchContextService.TeamInfo("A", List.of("Alice Rao", "Beth Sen")),
                    new MatchContextService.TeamInfo("B", List.of("Cara Khan"))),
            List.of(new MatchContextService.InningsInfo(1, "A", "B", 12, 1, 9,
                    List.of(new MatchContextService.PlayerStats("Alice Rao", 9, 6, true)),
                    List.of(new MatchContextService.BowlingStats("Cara Khan", 12, 9, 1)))),
            List.of(new MatchContextService.Delivery(1, 2, 3, "Alice Rao", "Cara Khan", 4, true, false)), 9);

    @Test void scoreOmitsPlayerAndDeliveryDetails() {
        String prompt = MatchPromptContext.compact(context, "What is the score?");
        assertTrue(prompt.contains("12/1"));
        assertFalse(prompt.contains("Alice Rao"));
        assertFalse(prompt.contains("Recent"));
    }

    @Test void battingQuestionOmitsBowlingAndSquads() {
        String prompt = MatchPromptContext.compact(context, "Who has scored the most runs?");
        assertTrue(prompt.contains("Alice Rao 9/6*"));
        assertFalse(prompt.contains("Cara Khan"));
        assertFalse(prompt.contains("Beth Sen"));
    }

    @Test void recentAndSquadQuestionsIncludeRequestedFacts() {
        String recent = MatchPromptContext.compact(context, "What happened in the last few balls?");
        assertTrue(recent.contains("1 2.3 Alice Rao/Cara Khan 4"));
        assertFalse(recent.contains("Bat ("));
        assertTrue(MatchPromptContext.compact(context, "Who is in the playing XI?").contains("Beth Sen"));
    }

    @Test void namedPlayerIncludesTheirTeamWithoutFullSquads() {
        String prompt = MatchPromptContext.compact(context, "How many runs did Rao score?");
        assertTrue(prompt.contains("Alice Rao"));
        assertFalse(prompt.contains("Beth Sen"));
    }
}
