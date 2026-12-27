package com.AccioJob.krikBuzz.prediction;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name="predictions", uniqueConstraints=@UniqueConstraint(columnNames={"window_id","user_id"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Prediction {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="window_id", nullable=false) private PredictionWindow window;
    @Column(name="user_id", nullable=false) private Long userId;
    @Column(name="match_id", updatable=false, length=50) private String matchId;
    @Convert(converter=RunBucketConverter.class) @Column(nullable=false) private RunBucket bucket;
    @Column(name="submitted_at", nullable=false) private Instant submittedAt;
    private Integer points;
    @Column(name="points_awarded") private Integer pointsAwarded;
    private String status;
    @Column(name="created_at", updatable=false) private Instant createdAt;
    @Column(name="scored_at") private Instant scoredAt;

    @PrePersist void initialize() {
        matchId = window.getMatchId();
        createdAt = submittedAt;
        syncScore();
    }
    @PreUpdate void updateScore() { syncScore(); }
    private void syncScore() {
        pointsAwarded = points == null ? 0 : points;
        status = points == null ? "PENDING" : "SCORED";
        if (points != null && scoredAt == null) scoredAt = Instant.now();
    }
}

