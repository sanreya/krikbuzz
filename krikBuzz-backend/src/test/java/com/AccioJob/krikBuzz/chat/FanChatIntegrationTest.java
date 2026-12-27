package com.AccioJob.krikBuzz.chat;

import com.AccioJob.krikBuzz.Auth.CustomUserDetails;
import com.AccioJob.krikBuzz.Entity.Match;
import com.AccioJob.krikBuzz.Entity.User;
import com.AccioJob.krikBuzz.Enum.MatchStatus;
import com.AccioJob.krikBuzz.Enum.MatchType;
import com.AccioJob.krikBuzz.Repository.MatchRepository;
import com.AccioJob.krikBuzz.Repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.mockito.Mockito.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:chat;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
@Transactional
class FanChatIntegrationTest {
    @Autowired FanChatController chat;
    @Autowired FanChatRepository messages;
    @Autowired MatchRepository matches;
    @Autowired UserRepository users;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @MockitoBean ChatModerator moderator;

    @BeforeEach void approveByDefault() {
        when(moderator.review(anyString())).thenReturn(ModerationState.APPROVED);
    }

    @Test void savesNamedMessagesAndReturnsOnlyTheRequestedRoom() {
        Instant now = Instant.now();
        for (String id : new String[]{"chat-one", "chat-two"}) {
            matches.save(Match.builder().id(id).matchName(id).matchType(MatchType.T20)
                    .status(MatchStatus.UPCOMING).startTime(now).endTime(now.plusSeconds(20000)).build());
        }
        User user = users.save(User.builder().name("Asha").email("asha@example.test").password("test").build());
        var principal = new CustomUserDetails(user);
        var first = chat.send("chat-one", new FanChatController.SendMessage("  Great shot!  "), principal);
        chat.send("chat-two", new FanChatController.SendMessage("Other room"), principal);
        var next = chat.send("chat-one", new FanChatController.SendMessage("What a catch"), principal);
        messages.flush();
        assertEquals("Asha", first.name());
        assertEquals("Great shot!", first.content());
        assertEquals(2, chat.history("chat-one", null, principal).size());
        assertEquals(next.id(), chat.history("chat-one", first.id(), principal).getFirst().id());
        assertEquals(1, chat.history("chat-two", null, principal).size());
        assertThrows(ResponseStatusException.class, () -> chat.history("missing", null, principal));
        assertThrows(ResponseStatusException.class, () -> chat.history("chat-one", null, null));
    }

    @Test void blocksFoulMessagesAndLimitsEachFanToFiveAttempts() {
        Instant now = Instant.now();
        String id = "chat-limits";
        matches.save(Match.builder().id(id).matchName(id).matchType(MatchType.T20)
                .status(MatchStatus.UPCOMING).startTime(now).endTime(now.plusSeconds(20000)).build());
        User user = users.save(User.builder().name("Fan").email("limit@example.test").password("test").build());
        var principal = new CustomUserDetails(user);
        when(moderator.review("blocked")).thenReturn(ModerationState.BLOCKED);
        when(moderator.review("unavailable")).thenReturn(ModerationState.REVIEW);
        var blocked = assertThrows(ResponseStatusException.class,
                () -> chat.send(id, new FanChatController.SendMessage("blocked"), principal));
        assertEquals(422, blocked.getStatusCode().value());
        var unapproved = assertThrows(ResponseStatusException.class,
                () -> chat.send(id, new FanChatController.SendMessage("unavailable"), principal));
        assertEquals(422, unapproved.getStatusCode().value());
        for (int i = 0; i < 3; i++)
            chat.send(id, new FanChatController.SendMessage("hello " + i), principal);
        var limited = assertThrows(ResponseStatusException.class,
                () -> chat.send(id, new FanChatController.SendMessage("sixth"), principal));
        assertEquals(429, limited.getStatusCode().value());
        assertEquals(3, chat.history(id, null, principal).size());
        assertEquals(5, messages.countByMatchIdAndUserIdAndChatInningsAndChatOver(id, user.getId(), 1, 1));
        jdbc.update("UPDATE fan_chat_messages SET created_at = ? WHERE match_id = ? AND user_id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(11)), id, user.getId());
        assertEquals("after cooldown", chat.send(id, new FanChatController.SendMessage("after cooldown"), principal).content());
    }
}
