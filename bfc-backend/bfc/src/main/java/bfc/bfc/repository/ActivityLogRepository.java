package bfc.bfc.repository;

import bfc.bfc.entities.ActivityLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long> {

    List<ActivityLog> findTop50ByOrderByCreatedAtDesc();

    List<ActivityLog> findTop1000ByOrderByIdAsc();

    long countByCreatedAtAfterAndUserIdNot(Instant since, Long userId);

    @Query("select count(a) from ActivityLog a " +
           "where a.userId <> :userId and a.createdAt > :since " +
           "and a.section is not null and trim(a.section) <> '' and a.section <> 'item'")
    long countValidSectionByCreatedAtAfterAndUserIdNot(@Param("userId") Long userId, @Param("since") Instant since);

    @Query("select count(a) from ActivityLog a " +
           "where a.userId <> :userId " +
           "and a.section is not null and trim(a.section) <> '' and a.section <> 'item'")
    long countValidSectionByUserIdNot(@Param("userId") Long userId);
}
