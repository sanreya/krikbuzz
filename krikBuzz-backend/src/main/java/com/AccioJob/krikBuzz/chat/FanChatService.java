package com.AccioJob.krikBuzz.chat;

import com.AccioJob.krikBuzz.Entity.Match;
import com.AccioJob.krikBuzz.live.LiveBallStore;
import java.time.Instant;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class FanChatService {
    private final EntityManager em;
    private final LiveBallStore balls;
    private final FanChatRepository messages;
    private final FanChatPublicationRepository publications;

    public FanChatService(EntityManager em, LiveBallStore balls, FanChatRepository messages, FanChatPublicationRepository publications) {
        this.em = em;
        this.balls = balls;
        this.messages = messages;
        this.publications = publications;
    }

    @Transactional
    public FanChatMessage reserve(String matchId, Long userId, String name, String content) {
        // The match lock also serializes delivery generation and concurrent chat submissions.
        if (em.find(Match.class, matchId, LockModeType.PESSIMISTIC_WRITE) == null)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found");
        Instant now = Instant.now();
        if (messages.countByMatchIdAndUserIdAndCreatedAtAfter(matchId, userId, now.minusSeconds(10)) >= 5)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "You can send up to 5 messages every 10 seconds.");
        var last = balls.last(matchId).orElse(null);
        int innings = last == null ? 1 : last.innings();
        int legalBalls = last == null ? 0 : last.legalBalls();
        if (last != null && (legalBalls >= 120 || last.wickets() >= 10) && innings < 2) {
            innings++;
            legalBalls = 0;
        }
        int over = Math.min(20, legalBalls / 6 + 1);
        return messages.saveAndFlush(new FanChatMessage(matchId, userId, name, content, innings, over));
    }

    @Transactional
    public FanChatPublication decide(Long id, ModerationState state) {
        var message = messages.findById(id).orElseThrow();
        em.find(Match.class, message.getMatchId(), LockModeType.PESSIMISTIC_WRITE);
        message.setModerationState(state == null ? ModerationState.REVIEW : state);
        if (state == ModerationState.APPROVED)
            return publications.saveAndFlush(new FanChatPublication(message.getMatchId(), message));
        return null;
    }
}
