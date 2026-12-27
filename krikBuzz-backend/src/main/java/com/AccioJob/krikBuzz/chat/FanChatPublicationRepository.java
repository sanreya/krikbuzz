package com.AccioJob.krikBuzz.chat;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface FanChatPublicationRepository extends JpaRepository<FanChatPublication, Long> {
    List<FanChatPublication> findByMatchIdOrderByIdDesc(String matchId, Pageable page);
    List<FanChatPublication> findByMatchIdAndIdGreaterThanOrderByIdAsc(String matchId, Long id, Pageable page);
}
