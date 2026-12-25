package com.AccioJob.krikBuzz.Entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(
        name = "match_squads",
        schema = "public",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_match_squad_player",
                        columnNames = {"match_id", "player_id"}
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MatchSquad {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // The match-team combination this player belongs to.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumns({
            @JoinColumn(
                    name = "match_id",
                    referencedColumnName = "match_id",
                    nullable = false
            ),
            @JoinColumn(
                    name = "team_id",
                    referencedColumnName = "team_id",
                    nullable = false
            )
    })
    private MatchTeam matchTeam;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "player_id", nullable = false)
    private Player player;

    @Column(name = "is_playing_xi", nullable = false)
    @Builder.Default
    private Boolean playingXi = false;

    @Column(name = "is_captain", nullable = false)
    @Builder.Default
    private Boolean captain = false;

    @Column(name = "is_wicket_keeper", nullable = false)
    @Builder.Default
    private Boolean wicketkeeper = false;
}
