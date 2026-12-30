package bfc.bfc.repository;

import bfc.bfc.entities.RecoveryToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface RecoveryTokenRepository extends JpaRepository<RecoveryToken, Long> {

    Optional<RecoveryToken> findByTokenHash(String tokenHash);

    boolean existsByTokenHash(String tokenHash);
}
