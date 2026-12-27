package com.AccioJob.krikBuzz.chat;

import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.ColumnDefault;

@Entity
@Table(name = "fan_chat_messages", indexes = @Index(name = "idx_fan_chat_match_id", columnList = "match_id,id"))
public class FanChatMessage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "match_id", nullable = false, length = 50)
    private String matchId;
    @Column(name = "user_id", nullable = false)
    private Long userId;
    @Column(name = "sender_name", nullable = false, length = 100)
    private String senderName;
    @Column(nullable = false, length = 500)
    private String content;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "moderation_state", nullable = false, length = 20)
    @ColumnDefault("'APPROVED'")
    private ModerationState moderationState = ModerationState.APPROVED;
    @Column(name = "chat_innings")
    private Integer chatInnings;
    @Column(name = "chat_over")
    private Integer chatOver;

    protected FanChatMessage() {}
    public FanChatMessage(String matchId, Long userId, String senderName, String content) {
        this.matchId = matchId;
        this.userId = userId;
        this.senderName = senderName;
        this.content = content;
        this.createdAt = Instant.now();
    }
    public FanChatMessage(String matchId, Long userId, String senderName, String content, int innings, int over) {
        this(matchId, userId, senderName, content);
        this.chatInnings = innings;
        this.chatOver = over;
        this.moderationState = ModerationState.REVIEW;
    }
    public void setModerationState(ModerationState state) { this.moderationState = state; }
    public ModerationState getModerationState() { return moderationState; }
    public String getMatchId() { return matchId; }
    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getSenderName() { return senderName; }
    public String getContent() { return content; }
    public Instant getCreatedAt() { return createdAt; }
}
