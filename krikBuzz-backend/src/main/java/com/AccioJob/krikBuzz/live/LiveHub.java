package com.AccioJob.krikBuzz.live;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import tools.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class LiveHub {
    private final ObjectMapper json;
    private final Map<String, Client> clients = new ConcurrentHashMap<>();
    public LiveHub(ObjectMapper json) { this.json = json; }

    private final class Client {
        final WebSocketSession session;
        record Message(String text, boolean live) {}
        final BlockingQueue<Message> queue = new LinkedBlockingQueue<>();
        final AtomicInteger pendingLive = new AtomicInteger();
        volatile boolean open = true;
        long lastSeq;
        String matchId;
        Client(WebSocketSession session, String matchId, long since) {
            this.session = session; this.matchId = matchId; this.lastSeq = since;
        }
        void start() {
            Thread.ofVirtual().start(() -> {
                try {
                    while (open && session.isOpen()) {
                        Message message = queue.poll(1, TimeUnit.SECONDS);
                        if (message != null) {
                            session.sendMessage(new TextMessage(message.text()));
                            if (message.live()) pendingLive.decrementAndGet();
                        }
                    }
                } catch (Exception ignored) {
                    // The reconnect path replays any messages this client missed.
                } finally {
                    clients.remove(session.getId(), this);
                    try { session.close(); } catch (Exception ignored) {}
                }
            });
        }
        void offer(String message) {
            if (pendingLive.incrementAndGet() > 2048) {
                open = false;
                try { session.close(CloseStatus.SERVICE_OVERLOAD); } catch (Exception ignored) {}
            } else queue.offer(new Message(message, true));
        }
        void replay(String message) { queue.offer(new Message(message, false)); }
    }
    public synchronized void add(WebSocketSession session, String matchId, long since) {
        Client client = new Client(session, matchId, since);
        clients.put(session.getId(), client);
        client.start();
    }
    public void remove(WebSocketSession session) {
        Client client = clients.remove(session.getId());
        if (client != null) client.open = false;
    }
    public synchronized int subscriberCount(String matchId) {
        return (int) clients.values().stream().filter(c -> c.open && c.matchId.equals(matchId)).count();
    }
    private String encode(Ball ball) {
        return json.writeValueAsString(Map.of("type", "ball", "matchId", ball.matchId(),
                "seq", ball.seq(), "ball", ball));
    }
    public synchronized void matchChanged(WebSocketSession session, String matchId) {
        Client client = clients.get(session.getId());
        if (client != null) client.replay(json.writeValueAsString(
                Map.of("type", "match_changed", "matchId", matchId)));
    }
    public synchronized void send(WebSocketSession session, Ball ball) {
        Client client = clients.get(session.getId());
        if (client != null && ball.seq() > client.lastSeq) {
            client.replay(encode(ball));
            client.lastSeq = ball.seq();
        }
    }
    public synchronized long minimumSequence() {
        return clients.values().stream().filter(c -> c.open)
                .mapToLong(c -> c.lastSeq).min().orElse(Long.MAX_VALUE);
    }
    public synchronized void broadcast(Ball ball) {
        String message = encode(ball);
        clients.values().forEach(client -> {
            if (!client.open || !client.matchId.equals(ball.matchId()) || ball.seq() <= client.lastSeq) return;
            if (client.open) {
                client.offer(message);
                client.lastSeq = ball.seq();
            }
        });
    }
    public synchronized void commentaryUpdated(Ball ball) {
        String message = json.writeValueAsString(Map.of("type", "commentary", "matchId", ball.matchId(),
                "seq", ball.seq(), "commentary", ball.commentary()));
        clients.values().forEach(client -> {
            if (client.open && client.matchId.equals(ball.matchId())) client.offer(message);
        });
    }
}
