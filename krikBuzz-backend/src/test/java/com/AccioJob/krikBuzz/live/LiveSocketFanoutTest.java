package com.AccioJob.krikBuzz.live;

import com.AccioJob.krikBuzz.Entity.Match;
import com.AccioJob.krikBuzz.Enum.MatchStatus;
import com.AccioJob.krikBuzz.Enum.MatchType;
import com.AccioJob.krikBuzz.Repository.MatchRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "prediction.window-seconds=0",
        "commentary.groq.api-key=",
        "spring.datasource.url=jdbc:h2:mem:m3_socket;DB_CLOSE_DELAY=-1"
})
@ActiveProfiles("test")
class LiveSocketFanoutTest {
    @LocalServerPort int port;
    @Autowired LiveMatchService matches;
    @Autowired MatchRepository repository;
    @Autowired ObjectMapper json;
    @MockitoBean PresetMatchEngine engine;

    record Received(String text, long at) {}
    static class Listener implements WebSocket.Listener {
        final BlockingQueue<Received> messages = new LinkedBlockingQueue<>();
        final StringBuilder buffer = new StringBuilder();
        @Override public void onOpen(WebSocket socket) { socket.request(1); }
        @Override public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
            buffer.append(data);
            if (last) {
                messages.add(new Received(buffer.toString(), System.nanoTime()));
                buffer.setLength(0);
            }
            socket.request(1);
            return null;
        }
    }
    record Client(WebSocket socket, Listener listener) {}

    private CompletableFuture<Client> connect(HttpClient http, long since) {
        var listener = new Listener();
        URI uri = URI.create("ws://localhost:" + port + "/api/matches/demo/live-socket?matchId=m3-test&since=" + since);
        return http.newWebSocketBuilder().header("Origin", "http://localhost:" + port)
                .buildAsync(uri, listener).thenApply(ws -> new Client(ws, listener));
    }

    private Received expect(Client client, long sequence) throws Exception {
        Received received = client.listener.messages.poll(5, TimeUnit.SECONDS);
        assertNotNull(received, "Missing ball " + sequence);
        var message = json.readTree(received.text);
        assertEquals("ball", message.path("type").asString());
        assertEquals(sequence, message.path("seq").asLong());
        return received;
    }

    private void expectWithin(Client client, long sequence, long started) throws Exception {
        Received received = expect(client, sequence);
        assertTrue(received.at() - started < TimeUnit.SECONDS.toNanos(1),
                "Live delivery exceeded one second for ball " + sequence);
    }

    @Test void fiftyClientsReceiveLiveBallsWithinOneSecondAndReplayInOrder() throws Exception {
        when(engine.advance(nullable(Ball.class), eq("m3-test"))).thenAnswer(call -> {
            Ball previous = call.getArgument(0);
            long seq = previous == null ? 1 : previous.seq() + 1;
            return new Ball(seq, 1, 1, (int) seq, true, 1, false, "Batter", "Bowler",
                    (int) seq, 0, (int) seq, "Single", System.currentTimeMillis(), 0, 1, "m3-test");
        });
        Instant now = Instant.now();
        repository.saveAndFlush(Match.builder().id("m3-test").matchName("Fanout test")
                .matchType(MatchType.T20).status(MatchStatus.UPCOMING)
                .startTime(now.minusSeconds(60)).endTime(now.plusSeconds(3600)).build());
        Ball first = matches.generateForMatch("m3-test");
        List<Client> clients = new ArrayList<>();
        try (HttpClient http = HttpClient.newHttpClient()) {
            try {
                var connections = new ArrayList<CompletableFuture<Client>>();
                for (int i = 0; i < 50; i++) connections.add(connect(http, first.seq()));
                for (var connection : connections) clients.add(connection.get(15, TimeUnit.SECONDS));

                long started = System.nanoTime();
                Ball second = matches.generateForMatch("m3-test");
                for (Client client : clients) expectWithin(client, second.seq(), started);

                clients.removeFirst().socket.abort();
                started = System.nanoTime();
                Ball third = matches.generateForMatch("m3-test");
                for (Client client : clients) expectWithin(client, third.seq(), started);
                Client reconnected = connect(http, second.seq()).get(10, TimeUnit.SECONDS);
                clients.add(reconnected);
                expect(reconnected, third.seq());

                started = System.nanoTime();
                Ball fourth = matches.generateForMatch("m3-test");
                for (Client client : clients) expectWithin(client, fourth.seq(), started);
            } finally {
                clients.forEach(client -> client.socket.abort());
            }
        }
    }
}
