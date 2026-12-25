package com.AccioJob.krikBuzz.Repository;
import com.AccioJob.krikBuzz.Entity.Innings;
import org.springframework.data.jpa.repository.JpaRepository;
public interface InningsRepository extends JpaRepository<Innings, Long> {
    java.util.Optional<Innings> findByMatchIdAndInningsNumber(String matchId, Integer inningsNumber);
}
