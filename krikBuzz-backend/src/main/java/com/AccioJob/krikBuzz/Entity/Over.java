package com.AccioJob.krikBuzz.Entity;

import com.AccioJob.krikBuzz.Enum.OverStatus;
import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity @Table(name = "overs", schema = "public",
        uniqueConstraints = @UniqueConstraint(columnNames = {"innings_id", "over_number"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Over {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "innings_id", nullable = false) private Innings innings;
    @Column(name = "over_number", nullable = false) private Integer overNumber;
    @Column(name = "total_runs", nullable = false) private Integer totalRuns;
    @Column(nullable = false) private Integer wickets;
    @Column(name = "legal_balls", nullable = false) private Integer legalBalls;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20) private OverStatus status;
    @Column(name = "started_at") private Instant startedAt;
    @Column(name = "completed_at") private Instant completedAt;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "bowler_id") private Player bowler;
}
