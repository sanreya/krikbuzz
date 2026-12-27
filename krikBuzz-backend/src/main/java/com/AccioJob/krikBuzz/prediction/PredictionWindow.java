package com.AccioJob.krikBuzz.prediction;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name="prediction_windows", uniqueConstraints=@UniqueConstraint(columnNames={"match_id","innings_number","over_number"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PredictionWindow {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="match_id", nullable=false, length=50) private String matchId;
    @Column(name="innings_number", nullable=false) private int innings;
    @Column(name="over_number", nullable=false) private int over;
    @Column(name="opens_at", nullable=false) private Instant opensAt;
    @Column(name="closes_at", nullable=false) private Instant closesAt;
    @Enumerated(EnumType.STRING) private RunBucket actualBucket;
    private Integer actualRuns;
}

