package com.exammate.backend.repository;

import com.exammate.backend.entity.Answer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
public interface AnswerRepository extends JpaRepository<Answer, Long> {

    @Query("""
            SELECT a FROM Answer a
            LEFT JOIN FETCH a.questionEntity q
            LEFT JOIN q.questionPaper qp
            WHERE a.user.id = :userId OR qp.user.id = :userId
            ORDER BY a.id DESC
            """)
    List<Answer> findAllByOwnerUserIdOrderByIdDesc(@Param("userId") Long userId);

    @Query("""
            SELECT a FROM Answer a
            LEFT JOIN FETCH a.user
            LEFT JOIN FETCH a.questionEntity q
            LEFT JOIN FETCH q.questionPaper qp
            LEFT JOIN FETCH qp.user
            WHERE a.id = :answerId
            """)
    Optional<Answer> findByIdWithOwnership(@Param("answerId") Long answerId);

    List<Answer> findByQuestionEntityQuestionPaperId(Long questionPaperId);

    List<Answer> findByQuestionEntityQuestionPaperUserIdOrderByIdDesc(Long userId);

    Optional<Answer> findByIdAndQuestionEntityQuestionPaperUserId(Long answerId, Long userId);

    @Modifying
    @Transactional
    @Query("""
            UPDATE Answer a
            SET a.user = (
                SELECT qp.user FROM Question q JOIN q.questionPaper qp WHERE q = a.questionEntity
            )
            WHERE a.user IS NULL AND a.questionEntity IS NOT NULL
            """)
    int backfillMissingAnswerUsers();
}
