package bfc.bfc.repository;

import bfc.bfc.entities.TotpPending;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TotpPendingRepository extends JpaRepository<TotpPending, Long> {

    Optional<TotpPending> findByEmail(String email);

    void deleteByEmail(String email);
}
