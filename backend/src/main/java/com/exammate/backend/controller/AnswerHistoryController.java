package com.exammate.backend.controller;

import com.exammate.backend.dto.AnswerHistoryResponse;
import com.exammate.backend.dto.AnswerUpdateRequest;
import com.exammate.backend.entity.Answer;
import com.exammate.backend.entity.User;
import com.exammate.backend.exception.ApiException;
import com.exammate.backend.repository.AnswerRepository;
import com.exammate.backend.service.CurrentUserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/answers")
public class AnswerHistoryController {

    private final AnswerRepository answerRepository;
    private final CurrentUserService currentUserService;

    public AnswerHistoryController(
            AnswerRepository answerRepository,
            CurrentUserService currentUserService) {
        this.answerRepository = answerRepository;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/history")
    public ResponseEntity<List<AnswerHistoryResponse>> getAnswerHistory() {
        User currentUser = currentUserService.getCurrentUser();

        List<AnswerHistoryResponse> response = answerRepository
                .findAllByOwnerUserIdOrderByIdDesc(currentUser.getId())
                .stream()
                .map(this::toHistoryResponse)
                .toList();

        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<AnswerHistoryResponse> getAnswerById(@PathVariable Long id) {
        User currentUser = currentUserService.getCurrentUser();
        Answer answer = findOwnedAnswerOrThrow(id, currentUser);
        return ResponseEntity.ok(toHistoryResponse(answer));
    }

    @PutMapping("/{id}")
    public ResponseEntity<AnswerHistoryResponse> updateAnswer(
            @PathVariable Long id,
            @Valid @RequestBody AnswerUpdateRequest request) {
        User currentUser = currentUserService.getCurrentUser();
        Answer answer = findOwnedAnswerOrThrow(id, currentUser);

        answer.setAnswer(request.getAnswer().trim());
        if (request.getQuestion() != null && !request.getQuestion().isBlank()) {
            answer.setQuestion(request.getQuestion().trim());
        }
        if (request.getMarks() != null) {
            answer.setMarks(request.getMarks());
        }
        if (answer.getUser() == null) {
            answer.setUser(currentUser);
        }

        Answer saved = answerRepository.save(answer);
        return ResponseEntity.ok(toHistoryResponse(saved));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> deleteAnswer(@PathVariable Long id) {
        User currentUser = currentUserService.getCurrentUser();
        Answer answer = findOwnedAnswerOrThrow(id, currentUser);
        answerRepository.delete(answer);
        return ResponseEntity.ok(Map.of("message", "Answer deleted successfully."));
    }

    private Answer findOwnedAnswerOrThrow(Long id, User currentUser) {
        Answer answer = answerRepository.findByIdWithOwnership(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Answer not found."));

        if (!answer.isOwnedBy(currentUser.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not authorized to access this answer.");
        }

        return answer;
    }

    private AnswerHistoryResponse toHistoryResponse(Answer answer) {
        String questionNumber = answer.getQuestionEntity() != null
                ? answer.getQuestionEntity().getQuestionNumber()
                : null;
        Long questionId = answer.getQuestionEntity() != null
                ? answer.getQuestionEntity().getId()
                : null;

        return new AnswerHistoryResponse(
                answer.getId(),
                answer.getQuestion(),
                answer.getMarks(),
                answer.getProvider(),
                answer.getModelUsed(),
                answer.getAnswer(),
                questionNumber,
                questionId,
                answer.getCreatedAt(),
                answer.getUpdatedAt()
        );
    }
}
