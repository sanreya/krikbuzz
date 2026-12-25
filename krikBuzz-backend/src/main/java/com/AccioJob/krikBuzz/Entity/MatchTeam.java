package com.AccioJob.krikBuzz.Entity;

import jakarta.persistence.*;
import lombok.*;


@Entity
@Table(name = "match_teams", schema = "public",
        uniqueConstraints = @UniqueConstraint(columnNames = {"match_id", "team_id"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MatchTeam {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "match_id", nullable = false)
    private Match match;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false)
    private Team team;

    @Column(name = "is_home", nullable = false)
    @Builder.Default private Boolean home = false;


}