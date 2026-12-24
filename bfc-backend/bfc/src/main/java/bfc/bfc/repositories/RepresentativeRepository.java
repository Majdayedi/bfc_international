package bfc.bfc.repositories;

import bfc.bfc.entities.Representative;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface RepresentativeRepository extends JpaRepository<Representative, Long> {
    Optional<Representative> findBySlug(String slug);

    @Query("SELECT r FROM Representative r WHERE :country MEMBER OF r.projectCountries OR :country MEMBER OF r.fallbackCountries")
    Optional<Representative> findByCountry(@Param("country") String country);
}
