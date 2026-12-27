package com.AccioJob.krikBuzz.Entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "team_players",
        schema = "public",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_team_player",
                        columnNames = {"team_id", "player_id"}
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TeamPlayer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false)
    private Team team;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "player_id", nullable = false)
    private Player player;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean active = true;

    @Column(name = "is_playing_xi", nullable = false, columnDefinition = "boolean not null default false")
    @Builder.Default
    private Boolean playingXi = false;

    @Column(name = "is_captain", nullable = false, columnDefinition = "boolean not null default false")
    @Builder.Default
    private Boolean captain = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}

