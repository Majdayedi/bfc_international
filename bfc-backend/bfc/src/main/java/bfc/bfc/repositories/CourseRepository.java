package bfc.bfc.repositories;

import bfc.bfc.entities.Course;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CourseRepository extends JpaRepository<Course, Long> {
    java.util.Optional<Course> findByTitle(String title);
}
