package com.AccioJob.krikBuzz.DTO;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class MatchTeamId implements Serializable {

    @Column(name = "match_id", length = 50)
    private String matchId;

    @Column(name = "team_id")
    private Long teamId;
}
