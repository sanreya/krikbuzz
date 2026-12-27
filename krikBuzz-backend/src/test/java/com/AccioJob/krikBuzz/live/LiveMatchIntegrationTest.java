package com.AccioJob.krikBuzz.live;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.WebSocketMessage;
import com.AccioJob.krikBuzz.Entity.Match;
import com.AccioJob.krikBuzz.Enum.MatchStatus;
import com.AccioJob.krikBuzz.Enum.MatchType;
import com.AccioJob.krikBuzz.Repository.MatchRepository;
import java.time.Instant;
import java.util.concurrent.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "prediction.window-seconds=0")
@ActiveProfiles("test")
class LiveMatchIntegrationTest {
    @Autowired LiveMatchService matches;
    @Autowired JdbcTemplate jdbc;
    @Autowired LiveHub hub;
    @Autowired LiveBallStore store;
    @MockitoBean PresetMatchEngine engine;
    @Autowired BallGenerator generator;
    @Autowired MatchRepository matchRepository;
    @Autowired org.springframework.transaction.support.TransactionTemplate transactions;
    @Autowired tools.jackson.databind.ObjectMapper json;
    @Autowired org.springframework.beans.factory.ObjectProvider<RedisBallPublisher> redis;
    @BeforeEach void mockEngine() {
        when(engine.advance(nullable(Ball.class), nullable(String.class))).thenAnswer(call -> {
            Ball previous = call.getArgument(0);
            String requested = call.getArgument(1);
            boolean changed = requested != null && !requested.equals("demo")
                    && (previous == null || !requested.equals(previous.matchId()));
            boolean complete = previous != null && previous.innings() >= 2
                    && (previous.legalBalls() >= 120 || previous.wickets() >= 10);
            String id = changed ? requested : complete ? "demo-" + java.util.UUID.randomUUID()
                    : previous == null ? "demo" : previous.matchId();
            return generator.next(changed || complete ? null : previous, System.currentTimeMillis())
                    .inMatch(id, previous == null ? 1 : previous.seq() + 1);
        });
    }
    @BeforeEach void seedMatches() {
        jdbc.update("DELETE FROM live_ball");
        jdbc.update("DELETE FROM prediction_windows");
        matchRepository.deleteAll();
        Instant now = Instant.now();
        int offset = 0;
        for (String id : java.util.List.of("demo", "new-match", "another-match")) {
            matchRepository.save(Match.builder().id(id).matchName(id).matchType(MatchType.T20)
                    .status(MatchStatus.UPCOMING).startTime(now.minusSeconds(30 - offset++))
                    .endTime(now.plusSeconds(3600)).build());
        }
    }
    @AfterEach void clear() { jdbc.update("DELETE FROM live_ball"); }

    @Test void storesAndReplaysOnlyNewBallsInOrder() {
        Ball first = matches.generate();
        Ball second = matches.generate();
        Ball third = matches.generate();
        assertEquals(first.seq() + 1, second.seq());
        assertEquals(java.util.List.of(second, third), matches.after(first.seq()));
        assertEquals(third.seq(), matches.score().get("seq"));
        assertTrue(matches.after(third.seq()).isEmpty());
    }

    @Test void reconnectReplaysOnlyTheMissingBallsForTheSameMatch() throws Exception {
        Ball first = matches.generate();
        Ball second = matches.generate();
        Ball third = matches.generate();
        var messages = new LinkedBlockingQueue<String>();
        WebSocketSession session = recordingSession("same", messages);
        try {
            matches.subscribe(session, first.matchId(), first.seq());
            assertTrue(messages.poll(2, TimeUnit.SECONDS).contains("\"seq\":" + second.seq()));
            assertTrue(messages.poll(2, TimeUnit.SECONDS).contains("\"seq\":" + third.seq()));
            assertNull(messages.poll(100, TimeUnit.MILLISECONDS));
        } finally { hub.remove(session); }
    }

    @Test void reconnectReplaysTheRequestedMatch() throws Exception {
        Ball old = matches.generate();
        matches.generate();
        Ball first = matches.generateForMatch("new-match");
        Ball second = matches.generateForMatch("new-match");
        var messages = new LinkedBlockingQueue<String>();
        WebSocketSession session = recordingSession("changed", messages);
        try {
            matches.subscribe(session, first.matchId(), 0);
            assertTrue(messages.poll(2, TimeUnit.SECONDS).contains("\"seq\":" + first.seq()));
            assertTrue(messages.poll(2, TimeUnit.SECONDS).contains("\"seq\":" + second.seq()));
            Ball live = matches.generateForMatch("new-match");
            assertTrue(messages.poll(2, TimeUnit.SECONDS).contains("\"seq\":" + live.seq()));
        } finally { hub.remove(session); }
    }

    @Test void connectedClientReceivesOnlyItsSelectedMatch() throws Exception {
        Ball old = matches.generate();
        var messages = new LinkedBlockingQueue<String>();
        WebSocketSession session = recordingSession("connected", messages);
        try {
            matches.subscribe(session, old.matchId(), old.seq());
            Ball next = matches.generateForMatch("another-match");
            assertNull(messages.poll(200, TimeUnit.MILLISECONDS));
            hub.remove(session);
            matches.subscribe(session, next.matchId(), 0);
            assertTrue(messages.poll(2, TimeUnit.SECONDS).contains("\"seq\":" + next.seq()));
        } finally { hub.remove(session); }
    }

    @Test void completedSecondInningsDoesNotGenerateAnotherBall() {
        Ball first = matches.generate();
        store.insert(new Ball(first.seq() + 1, 2, 20, 6, true, 0, false,
                first.batter(), first.bowler(), 100, 5, 120, "Final ball",
                first.createdAt(), 0, 1, first.matchId()));
        assertNull(matches.generate());
        assertEquals(2, matches.after(first.matchId(), 0).size());
    }

    private Ball selectedBall() {
        Ball ball = matches.generate();
        jdbc.update("UPDATE live_ball SET legal=true, legal_balls=2 WHERE seq=?", ball.seq());
        return store.bySequence(ball.seq()).orElseThrow();
    }

    @Test void generatedCommentaryIsSavedAndPushedOnce() {
        Ball ball = selectedBall();
        LiveHub notifications = mock(LiveHub.class);
        CommentaryWorker worker = new CommentaryWorker(jdbc, transactions, store, notifications, redis, json,
                "test-key", "test-model") {
            @Override String generate(Ball delivery) { return "A crisp delivery from the bowler."; }
        };
        try {
            worker.enqueue(ball);
            worker.processOne();
            worker.processOne();
            Ball saved = store.bySequence(ball.seq()).orElseThrow();
            assertEquals("A crisp delivery from the bowler.", saved.commentary());
            assertEquals("DONE", jdbc.queryForObject("SELECT state FROM commentary_jobs WHERE seq=?", String.class, ball.seq()));
            verify(notifications, times(1)).commentaryUpdated(saved);
        } finally {
            jdbc.update("DELETE FROM commentary_jobs WHERE seq=?", ball.seq());
        }
    }

    @Test void failedCommentaryKeepsTheTemplateWithoutRetrying() {
        Ball ball = selectedBall();
        CommentaryWorker worker = new CommentaryWorker(jdbc, transactions, store, mock(LiveHub.class), redis, json,
                "test-key", "test-model") {
            @Override String generate(Ball delivery) { throw new IllegalStateException(); }
        };
        try {
            worker.enqueue(ball);
            worker.processOne();
            worker.processOne();
            assertEquals(ball.commentary(), store.bySequence(ball.seq()).orElseThrow().commentary());
            assertEquals("FAILED", jdbc.queryForObject("SELECT state FROM commentary_jobs WHERE seq=?", String.class, ball.seq()));
            assertEquals(1, jdbc.queryForObject("SELECT attempts FROM commentary_jobs WHERE seq=?", Integer.class, ball.seq()));
        } finally {
            jdbc.update("DELETE FROM commentary_jobs WHERE seq=?", ball.seq());
        }
    }

    private WebSocketSession recordingSession(String id, BlockingQueue<String> messages) throws Exception {
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn(id);
        when(session.isOpen()).thenReturn(true);
        doAnswer(call -> {
            WebSocketMessage<?> message = call.getArgument(0);
            messages.offer(message.getPayload().toString());
            return null;
        }).when(session).sendMessage(any());
        return session;
    }
}
