package com.exammate.backend.controller;

import com.exammate.backend.dto.AnswerRequest;
import com.exammate.backend.dto.AnswerResponse;
import com.exammate.backend.entity.User;
import com.exammate.backend.service.AIProviderFactory;
import com.exammate.backend.service.AnswerGenerationService;
import com.exammate.backend.service.CurrentUserService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/answers")
public class AnswerController {

    private final AnswerGenerationService answerGenerationService;
    private final AIProviderFactory aiProviderFactory;
    private final CurrentUserService currentUserService;

    public AnswerController(
            AnswerGenerationService answerGenerationService,
            AIProviderFactory aiProviderFactory,
            CurrentUserService currentUserService) {
        this.answerGenerationService = answerGenerationService;
        this.aiProviderFactory = aiProviderFactory;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/providers")
    public ResponseEntity<Map<String, Boolean>> getProviderAvailability() {
        return ResponseEntity.ok(aiProviderFactory.getProviderAvailability());
    }

    @PostMapping("/generate")
    public ResponseEntity<AnswerResponse> generateAnswer(@Valid @RequestBody AnswerRequest request) {
        User currentUser = currentUserService.getCurrentUser();
        AnswerResponse response = answerGenerationService.generateAndSaveAnswer(request, currentUser);
        return ResponseEntity.ok(response);
    }
}
