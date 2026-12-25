package com.AccioJob.krikBuzz.match.DTO;

import com.AccioJob.krikBuzz.Entity.*;
import java.util.List;

public record SetupData(Selection home, Selection away) {
    public record Selection(Team team, List<Player> players, Player captain, Player keeper) {}
}
