package com.AccioJob.krikBuzz.chat;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Reconcile the legacy message column with the current chat mapping. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class FanChatSchemaMigration implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    public FanChatSchemaMigration(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        var legacyColumns = jdbc.queryForList("""
            SELECT is_nullable FROM information_schema.columns
            WHERE table_schema = current_schema()
              AND lower(table_name) = 'fan_chat_messages' AND lower(column_name) = 'message'
            """, String.class);
        if (legacyColumns.isEmpty()) return;

        jdbc.update("""
            UPDATE fan_chat_messages SET content = message
            WHERE content IS NULL AND message IS NOT NULL
            """);
        // Hibernate update retains old columns. New inserts only populate content.
        if ("NO".equalsIgnoreCase(legacyColumns.getFirst())) {
            jdbc.execute("ALTER TABLE fan_chat_messages ALTER COLUMN message DROP NOT NULL");
        }
    }
}
