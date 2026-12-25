package com.AccioJob.krikBuzz.Entity;

import com.AccioJob.krikBuzz.Enum.*;
import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "matches", schema = "public")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Match {
    @Id @Column(name = "id", length = 50)
    private String id;
    @Column(name = "match_name", nullable = false, length = 150)
    private String matchName;
    @Enumerated(EnumType.STRING)
    @Column(name = "match_type", nullable = false, length = 20)
    private MatchType matchType;
    @Column(length = 150)
    private String venue;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default private MatchStatus status = MatchStatus.UPCOMING;
    @Column(name = "start_time") private Instant startTime;
    @Column(name = "end_time") private Instant endTime;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "toss_winner_team_id") private Team tossWinner;
    @Enumerated(EnumType.STRING)
    @Column(name = "toss_decision", length = 10) private TossDecision tossDecision;
    @Column(name = "overs_per_innings") private Integer oversPerInnings;
    @Column(name = "current_innings_number") private Integer currentInningsNumber;
    @OneToMany(mappedBy = "match", fetch = FetchType.LAZY)
    @Builder.Default private List<MatchTeam> matchTeams = new ArrayList<>();
    @PrePersist void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
