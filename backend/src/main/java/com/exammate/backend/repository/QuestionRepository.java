package com.exammate.backend.repository;

import com.exammate.backend.entity.Question;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
public interface QuestionRepository extends JpaRepository<Question, Long> {

    @Query("""
            SELECT q FROM Question q
            LEFT JOIN FETCH q.questionPaper qp
            LEFT JOIN FETCH qp.user
            WHERE q.id = :id
            """)
    Optional<Question> findByIdWithPaperAndUser(@Param("id") Long id);

    List<Question> findByQuestionPaperId(Long questionPaperId);

    long countByQuestionPaperId(Long questionPaperId);

    @Transactional
    void deleteByQuestionPaperId(Long questionPaperId);
}
