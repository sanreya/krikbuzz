package com.AccioJob.krikBuzz.Repository;
import com.AccioJob.krikBuzz.Entity.Over;
import org.springframework.data.jpa.repository.JpaRepository;
public interface OverRepository extends JpaRepository<Over, Long> {
    java.util.Optional<Over> findByInningsIdAndOverNumber(Long inningsId, Integer overNumber);
}
