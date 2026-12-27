package com.AccioJob.krikBuzz.chat;

import jakarta.persistence.*;

@Entity
@Table(name = "fan_chat_publications", indexes = @Index(name = "idx_chat_publication_match", columnList = "match_id,id"))
public class FanChatPublication {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "match_id", nullable = false, length = 50)
    private String matchId;
    @OneToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "message_id", nullable = false, unique = true)
    private FanChatMessage message;

    protected FanChatPublication() {}
    public FanChatPublication(String matchId, FanChatMessage message) {
        this.matchId = matchId;
        this.message = message;
    }
    public Long getId() { return id; }
    public FanChatMessage getMessage() { return message; }
}
