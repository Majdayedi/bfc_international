package bfc.bfc.repository;

import bfc.bfc.entities.TotpUsedCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TotpUsedCodeRepository extends JpaRepository<TotpUsedCode, Long> {

    Optional<TotpUsedCode> findByUserIdAndCode(@Param("userId") Long userId, @Param("code") String code);

    List<TotpUsedCode> findByUserId(Long userId);
}
