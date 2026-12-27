package com.AccioJob.krikBuzz.chat;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
public class FanChatPublicationMigration implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    public FanChatPublicationMigration(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        jdbc.update("""
            INSERT INTO fan_chat_publications (match_id, message_id)
            SELECT m.match_id, m.id FROM fan_chat_messages m
            WHERE m.moderation_state = 'APPROVED'
              AND NOT EXISTS (SELECT 1 FROM fan_chat_publications p WHERE p.message_id = m.id)
            ORDER BY m.id
            """);
    }
}
