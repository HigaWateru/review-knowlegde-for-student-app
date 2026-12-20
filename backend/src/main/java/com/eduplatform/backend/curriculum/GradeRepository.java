package com.eduplatform.backend.curriculum;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface GradeRepository extends JpaRepository<Grade, Long> {
    List<Grade> findAllByOrderByLevelNumberAsc();
    List<Grade> findByActiveTrueOrderByLevelNumberAsc();
    Optional<Grade> findByLevelNumber(Integer levelNumber);
}
