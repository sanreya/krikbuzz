package com.AccioJob.krikBuzz.chat;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.time.Instant;

public interface FanChatRepository extends JpaRepository<FanChatMessage, Long> {
    List<FanChatMessage> findByMatchIdAndModerationStateOrderByIdDesc(String matchId, ModerationState state, Pageable page);
    List<FanChatMessage> findByMatchIdAndModerationStateAndIdGreaterThanOrderByIdAsc(String matchId, ModerationState state, Long id, Pageable page);
    long countByMatchIdAndUserIdAndChatInningsAndChatOver(String matchId, Long userId, Integer innings, Integer over);
    long countByMatchIdAndUserIdAndCreatedAtAfter(String matchId, Long userId, Instant since);
}
