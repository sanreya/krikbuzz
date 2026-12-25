package com.AccioJob.krikBuzz.Entity;

import com.AccioJob.krikBuzz.Enum.InningsStatus;
import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity @Table(name = "innings", schema = "public",
        uniqueConstraints = @UniqueConstraint(columnNames = {"match_id", "innings_number"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Innings {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "match_id", nullable = false) private Match match;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "batting_team_id", nullable = false) private Team battingTeam;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bowling_team_id", nullable = false) private Team bowlingTeam;
    @Column(name = "innings_number", nullable = false) private Integer inningsNumber;
    @Column(name = "total_runs", nullable = false) private Integer totalRuns;
    @Column(name = "total_wickets", nullable = false) private Integer totalWickets;
    @Column(name = "legal_balls", nullable = false) private Integer legalBalls;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20) private InningsStatus status;
    @Column(name = "started_at") private Instant startedAt;
    @Column(name = "ended_at") private Instant endedAt;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "striker_id") private Player striker;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "non_striker_id") private Player nonStriker;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "current_bowler_id") private Player currentBowler;
}
