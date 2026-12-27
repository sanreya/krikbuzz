package com.AccioJob.krikBuzz.chat;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LocalProfanityFilterTest {
    @Test void allowsGreetingsAndCricketTalk() {
        for (String message : new String[]{"Hi", "Hello everyone", "What a shot!", "That was a good ball", "Great catch 🔥"})
            assertEquals(ModerationState.APPROVED, LocalProfanityFilter.review(message));
    }

    @Test void blocksCommonProfanityWithoutMatchingPartsOfWords() {
        assertEquals(ModerationState.BLOCKED, LocalProfanityFilter.review("that was shit"));
        assertEquals(ModerationState.BLOCKED, LocalProfanityFilter.review("f\u200Duck"));
        assertEquals(ModerationState.APPROVED, LocalProfanityFilter.review("What a classic"));
    }

    @Test void missingKeyUsesLocalFilter() {
        var moderator = new OpenAiChatModerator("", "unused", null);
        assertEquals(ModerationState.APPROVED, moderator.review("Hello"));
        assertEquals(ModerationState.BLOCKED, moderator.review("shit"));
    }
}
