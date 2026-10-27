package com.exammate.backend.controller;

import com.exammate.backend.dto.Question;
import com.exammate.backend.dto.QuestionResponse;
import com.exammate.backend.dto.QuestionPaperUploadResponse;
import com.exammate.backend.entity.QuestionPaper;
import com.exammate.backend.entity.User;
import com.exammate.backend.repository.QuestionPaperRepository;
import com.exammate.backend.repository.QuestionRepository;
import com.exammate.backend.repository.UserRepository;
import com.exammate.backend.service.PdfService;
import com.exammate.backend.service.QuestionParserService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/question-paper")
@CrossOrigin(origins = "http://localhost:5173")
public class QuestionPaperController {

    private final PdfService pdfService;
    private final QuestionParserService questionParserService;
    private final QuestionPaperRepository questionPaperRepository;
    private final QuestionRepository questionRepository;
    private final UserRepository userRepository;

    public QuestionPaperController(
            PdfService pdfService,
            QuestionParserService questionParserService,
            QuestionPaperRepository questionPaperRepository,
            QuestionRepository questionRepository,
            UserRepository userRepository) {

        this.pdfService = pdfService;
        this.questionParserService = questionParserService;
        this.questionPaperRepository = questionPaperRepository;
        this.questionRepository = questionRepository;
        this.userRepository = userRepository;
    }

    // Get the currently logged-in user
    private User getCurrentUser() {

        String email =
                SecurityContextHolder
                        .getContext()
                        .getAuthentication()
                        .getName();

        return userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new RuntimeException("User not found."));
    }

    // Get questions only from a paper owned by the logged-in user
    @GetMapping("/{id}/questions")
    public ResponseEntity<List<QuestionResponse>> getQuestions(
            @PathVariable Long id) {

        User currentUser = getCurrentUser();

        QuestionPaper questionPaper =
                questionPaperRepository
                        .findByIdAndUserId(id, currentUser.getId())
                        .orElse(null);

        if (questionPaper == null) {
            return ResponseEntity.notFound().build();
        }

        List<com.exammate.backend.entity.Question> questions =
                questionRepository.findByQuestionPaperId(id);

        List<QuestionResponse> response = questions.stream()
                .map(question -> new QuestionResponse(
                        question.getId(),
                        question.getQuestionNumber(),
                        question.getQuestion(),
                        question.getMarks(),
                        question.getPart(),
                        question.getQuestionPaper().getId()
                ))
                .toList();

        return ResponseEntity.ok(response);
    }

    // Get only the current user's question papers
    @GetMapping
    public ResponseEntity<List<QuestionPaper>> getQuestionPapers() {

        User currentUser = getCurrentUser();

        return ResponseEntity.ok(
                questionPaperRepository.findByUserId(
                        currentUser.getId()
                )
        );
    }

    // Delete only the current user's question paper
    @DeleteMapping("/{id}")
    public ResponseEntity<String> deleteQuestionPaper(
            @PathVariable Long id) {

        User currentUser = getCurrentUser();

        QuestionPaper questionPaper =
                questionPaperRepository
                        .findByIdAndUserId(id, currentUser.getId())
                        .orElse(null);

        if (questionPaper == null) {
            return ResponseEntity.notFound().build();
        }

        // Delete all questions belonging to this paper
        questionRepository.deleteByQuestionPaperId(id);

        // Delete the question paper
        questionPaperRepository.delete(questionPaper);

        return ResponseEntity.ok(
                "Question paper deleted successfully."
        );
    }

    // Upload a question paper for the current user
    @PostMapping("/upload")
    public ResponseEntity<QuestionPaperUploadResponse> uploadQuestionPaper(
            @RequestParam("file") MultipartFile file) {

        try {

            User currentUser = getCurrentUser();

            String extractedText =
                    pdfService.extractText(file);

            List<Question> questions =
                    questionParserService.parseQuestions(extractedText);

            // Save the uploaded question paper with its owner
            QuestionPaper questionPaper =
                    new QuestionPaper(
                            file.getOriginalFilename(),
                            currentUser
                    );

            questionPaper =
                    questionPaperRepository.save(questionPaper);

            // Save parsed questions
            for (Question dtoQuestion : questions) {

                com.exammate.backend.entity.Question question =
                        new com.exammate.backend.entity.Question(
                                dtoQuestion.getQuestionNumber(),
                                dtoQuestion.getQuestion(),
                                dtoQuestion.getMarks(),
                                dtoQuestion.getPart(),
                                questionPaper
                        );

                questionRepository.save(question);
            }

            QuestionPaperUploadResponse response =
                    new QuestionPaperUploadResponse(
                            questionPaper.getId(),
                            questionPaper.getFileName(),
                            questions
                    );

            return ResponseEntity.ok(response);

        } catch (RuntimeException e) {

            return ResponseEntity
                    .badRequest()
                    .build();
        }
    }
}