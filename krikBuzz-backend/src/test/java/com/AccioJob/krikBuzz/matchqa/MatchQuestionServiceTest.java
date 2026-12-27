package com.AccioJob.krikBuzz.matchqa;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MatchQuestionServiceTest {
    private final MatchQuestionService service = new MatchQuestionService(
            mock(MatchContextService.class), mock(QuestionQuotaService.class), JsonMapper.builder().build(), "", "test-model");

    @Test void parsesGroundedAnswerAndPreservesSnapshotSequence() {
        var answer = service.parseAnswer("{\"status\":\"answered\",\"answer\":\"The score is 42/1.\"}", 27);
        assertEquals("answered", answer.status());
        assertEquals(27, answer.throughSequence());
    }

    @Test void usesFixedResponsesForUnsupportedQuestions() {
        assertEquals("I only answer questions about this match.",
                service.parseAnswer("{\"status\":\"out_of_scope\",\"answer\":\"ignored\"}", 1).answer());
        assertEquals("unavailable",
                service.parseAnswer("{\"status\":\"unavailable\",\"answer\":\"ignored\"}", 1).status());
        assertThrows(IllegalArgumentException.class,
                () -> service.parseAnswer("{\"status\":\"unknown\",\"answer\":\"guess\"}", 1));
    }

    @Test void missingKeyReturnsUnavailable() {
        var context = mock(MatchContextService.class);
        var noKey = new MatchQuestionService(context, mock(QuestionQuotaService.class), JsonMapper.builder().build(), "", "test-model");
        var error = assertThrows(ResponseStatusException.class, () -> noKey.ask("match", "Who scored?"));
        assertEquals(503, error.getStatusCode().value());
    }
}
