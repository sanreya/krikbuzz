package com.AccioJob.krikBuzz.Repository;

import com.AccioJob.krikBuzz.Entity.Player;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlayerRepository extends JpaRepository<Player, Long> {}
