package com.exammate.backend.controller;

import com.exammate.backend.dto.AnswerHistoryResponse;
import com.exammate.backend.entity.Answer;
import com.exammate.backend.entity.User;
import com.exammate.backend.repository.AnswerRepository;
import com.exammate.backend.repository.UserRepository;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/answers")
@CrossOrigin(origins = "http://localhost:5173")
public class AnswerHistoryController {

    private final AnswerRepository answerRepository;
    private final UserRepository userRepository;

    public AnswerHistoryController(
            AnswerRepository answerRepository,
            UserRepository userRepository) {

        this.answerRepository = answerRepository;
        this.userRepository = userRepository;
    }

    @GetMapping("/history")
    public ResponseEntity<List<AnswerHistoryResponse>> getAnswerHistory() {

        String email =
                SecurityContextHolder
                        .getContext()
                        .getAuthentication()
                        .getName();

        User currentUser =
                userRepository.findByEmail(email)
                        .orElseThrow(() ->
                                new RuntimeException("User not found."));

        List<Answer> answers =
                answerRepository
                        .findByQuestionEntityQuestionPaperUserIdOrderByIdDesc(
                                currentUser.getId()
                        );

        List<AnswerHistoryResponse> response =
                answers.stream()
                        .map(answer -> new AnswerHistoryResponse(
                                answer.getId(),
                                answer.getQuestion(),
                                answer.getMarks(),
                                answer.getProvider(),
                                answer.getAnswer(),
                                answer.getQuestionEntity()
                                        .getQuestionNumber()
                        ))
                        .toList();

        return ResponseEntity.ok(response);
    }
    @GetMapping("/{id}")
public ResponseEntity<AnswerHistoryResponse> getAnswerById(
        @PathVariable Long id) {

    String email =
            SecurityContextHolder
                    .getContext()
                    .getAuthentication()
                    .getName();

    User currentUser =
            userRepository.findByEmail(email)
                    .orElseThrow(() ->
                            new RuntimeException("User not found."));

    Answer answer =
            answerRepository
                    .findByIdAndQuestionEntityQuestionPaperUserId(
                            id,
                            currentUser.getId()
                    )
                    .orElse(null);

    if (answer == null) {
        return ResponseEntity.notFound().build();
    }

    AnswerHistoryResponse response =
            new AnswerHistoryResponse(
                    answer.getId(),
                    answer.getQuestion(),
                    answer.getMarks(),
                    answer.getProvider(),
                    answer.getAnswer(),
                    answer.getQuestionEntity()
                            .getQuestionNumber()
            );

    return ResponseEntity.ok(response);
}

@DeleteMapping("/{id}")
public ResponseEntity<String> deleteAnswer(
        @PathVariable Long id) {

    String email =
            SecurityContextHolder
                    .getContext()
                    .getAuthentication()
                    .getName();

    User currentUser =
            userRepository.findByEmail(email)
                    .orElseThrow(() ->
                            new RuntimeException("User not found."));

    Answer answer =
            answerRepository
                    .findByIdAndQuestionEntityQuestionPaperUserId(
                            id,
                            currentUser.getId()
                    )
                    .orElse(null);

    if (answer == null) {
        return ResponseEntity.notFound().build();
    }

    answerRepository.delete(answer);

    return ResponseEntity.ok(
            "Answer deleted successfully."
    );
}

}