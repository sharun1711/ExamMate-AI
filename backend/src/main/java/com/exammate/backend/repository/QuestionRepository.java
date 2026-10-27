package com.exammate.backend.repository;

import com.exammate.backend.entity.Question;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public interface QuestionRepository extends JpaRepository<Question, Long> {

    List<Question> findByQuestionPaperId(Long questionPaperId);

    @Transactional
    void deleteByQuestionPaperId(Long questionPaperId);
}