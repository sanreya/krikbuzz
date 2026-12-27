package com.AccioJob.krikBuzz.chat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:chatmigration;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
class FanChatSchemaMigrationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired FanChatSchemaMigration migration;
    @Autowired FanChatRepository messages;

    @Test void preservesLegacyMessagesAndAllowsNewInserts() {
        jdbc.execute("ALTER TABLE fan_chat_messages ADD COLUMN message VARCHAR(500) NOT NULL");
        jdbc.execute("ALTER TABLE fan_chat_messages ALTER COLUMN content DROP NOT NULL");
        jdbc.update("""
            INSERT INTO fan_chat_messages (match_id, user_id, sender_name, created_at, message)
            VALUES ('legacy', 1, 'Fan', CURRENT_TIMESTAMP, 'Old message')
            """);
        migration.run(new DefaultApplicationArguments());
        migration.run(new DefaultApplicationArguments());
        assertEquals("Old message", jdbc.queryForObject(
                "SELECT content FROM fan_chat_messages WHERE match_id='legacy'", String.class));
        var saved = messages.saveAndFlush(new FanChatMessage("legacy", 1L, "Fan", "New message"));
        assertNotNull(saved.getId());
        assertEquals("New message", messages.findById(saved.getId()).orElseThrow().getContent());
    }
}
