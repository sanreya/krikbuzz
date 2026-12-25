package com.AccioJob.krikBuzz.live;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.WebSocketMessage;
import java.util.concurrent.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class LiveMatchIntegrationTest {
    @Autowired LiveMatchService matches;
    @Autowired JdbcTemplate jdbc;
    @Autowired LiveHub hub;
    @Autowired LiveBallStore store;
    @MockitoBean PresetMatchEngine engine;
    @Autowired BallGenerator generator;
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
    @BeforeEach @AfterEach void clear() { jdbc.update("DELETE FROM live_ball"); }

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

    @Test void reconnectWithOldMatchReplaysNewMatchFromItsFirstBall() throws Exception {
        Ball old = matches.generate();
        matches.generate();
        Ball first = matches.generateForMatch("new-match");
        Ball second = matches.generate();
        var messages = new LinkedBlockingQueue<String>();
        WebSocketSession session = recordingSession("changed", messages);
        try {
            matches.subscribe(session, old.matchId(), old.seq() + 100);
            assertTrue(messages.poll(2, TimeUnit.SECONDS).contains("match_changed"));
            assertTrue(messages.poll(2, TimeUnit.SECONDS).contains("\"seq\":" + first.seq()));
            assertTrue(messages.poll(2, TimeUnit.SECONDS).contains("\"seq\":" + second.seq()));
            Ball live = matches.generate();
            assertTrue(messages.poll(2, TimeUnit.SECONDS).contains("\"seq\":" + live.seq()));
        } finally { hub.remove(session); }
    }

    @Test void connectedClientReceivesMatchChangeBeforeTheNewBall() throws Exception {
        Ball old = matches.generate();
        var messages = new LinkedBlockingQueue<String>();
        WebSocketSession session = recordingSession("connected", messages);
        try {
            matches.subscribe(session, old.matchId(), old.seq());
            Ball next = matches.generateForMatch("another-match");
            String change = messages.poll(2, TimeUnit.SECONDS);
            assertNotNull(change);
            assertTrue(change.contains("match_changed") && change.contains(next.matchId()));
            assertTrue(messages.poll(2, TimeUnit.SECONDS).contains("\"seq\":" + next.seq()));
        } finally { hub.remove(session); }
    }

    @Test void completedSecondInningsStartsANewMatch() {
        Ball first = matches.generate();
        store.insert(new Ball(first.seq() + 1, 2, 20, 6, true, 0, false,
                first.batter(), first.bowler(), 100, 5, 120, "Final ball",
                first.createdAt(), 0, 1, first.matchId()));
        Ball next = matches.generate();
        assertNotEquals(first.matchId(), next.matchId());
        assertEquals(1, next.innings());
        assertEquals(1, next.over());
        assertEquals(1, next.delivery());
        assertEquals(java.util.List.of(next), matches.after(next.matchId(), 0));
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
