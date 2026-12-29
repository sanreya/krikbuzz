package com.AccioJob.krikBuzz.live;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.*;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

@Configuration
@EnableWebSocket
public class LiveSocketConfig implements WebSocketConfigurer {
    private final LiveMatchService matches;
    private final LiveHub hub;
    public LiveSocketConfig(LiveMatchService matches, LiveHub hub) {
        this.matches = matches;
        this.hub = hub;
    }
    @Override public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(new TextWebSocketHandler() {
            @Override public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                var uri = UriComponentsBuilder.fromUri(session.getUri()).build().getQueryParams();
                String match = uri.getFirst("matchId");
                long since;
                try { since = Long.parseLong(uri.getFirst("since") == null ? "0" : uri.getFirst("since")); }
                catch (NumberFormatException e) { session.close(CloseStatus.BAD_DATA); return; }
                if (since < 0) { session.close(CloseStatus.BAD_DATA); return; }
                matches.subscribe(session, match, since);
            }
            @Override public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
                hub.remove(session);
            }
        }, "/matches/demo/live-socket")
        .setAllowedOrigins("https://krikbuzz-pink.vercel.app");
    }
}
