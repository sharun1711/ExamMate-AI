package com.exammate.backend.repository;

import com.exammate.backend.entity.QuestionPaper;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface QuestionPaperRepository extends JpaRepository<QuestionPaper, Long> {

    List<QuestionPaper> findByUserId(Long userId);

    Optional<QuestionPaper> findByIdAndUserId(Long id, Long userId);
}