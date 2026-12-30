package bfc.bfc.repository;

import bfc.bfc.entities.PendingPasswordChange;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PendingPasswordChangeRepository extends JpaRepository<PendingPasswordChange, Long> {
    Optional<PendingPasswordChange> findByUserId(Long userId);

    void deleteByUserId(Long userId);
}
