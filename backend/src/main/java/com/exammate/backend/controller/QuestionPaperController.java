package com.exammate.backend.controller;

import com.exammate.backend.dto.Question;
import com.exammate.backend.dto.QuestionPaperSummaryResponse;
import com.exammate.backend.dto.QuestionPaperUploadResponse;
import com.exammate.backend.dto.QuestionResponse;
import com.exammate.backend.entity.Answer;
import com.exammate.backend.entity.QuestionPaper;
import com.exammate.backend.entity.User;
import com.exammate.backend.exception.ApiException;
import com.exammate.backend.repository.AnswerRepository;
import com.exammate.backend.repository.QuestionPaperRepository;
import com.exammate.backend.repository.QuestionRepository;
import com.exammate.backend.service.CurrentUserService;
import com.exammate.backend.service.PdfService;
import com.exammate.backend.service.QuestionParserService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/question-paper")
public class QuestionPaperController {

    private final PdfService pdfService;
    private final QuestionParserService questionParserService;
    private final QuestionPaperRepository questionPaperRepository;
    private final QuestionRepository questionRepository;
    private final AnswerRepository answerRepository;
    private final CurrentUserService currentUserService;

    public QuestionPaperController(
            PdfService pdfService,
            QuestionParserService questionParserService,
            QuestionPaperRepository questionPaperRepository,
            QuestionRepository questionRepository,
            AnswerRepository answerRepository,
            CurrentUserService currentUserService) {
        this.pdfService = pdfService;
        this.questionParserService = questionParserService;
        this.questionPaperRepository = questionPaperRepository;
        this.questionRepository = questionRepository;
        this.answerRepository = answerRepository;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/{id}/questions")
    public ResponseEntity<List<QuestionResponse>> getQuestions(@PathVariable Long id) {
        User currentUser = currentUserService.getCurrentUser();
        QuestionPaper questionPaper = findOwnedPaperOrThrow(id, currentUser);

        List<com.exammate.backend.entity.Question> questions =
                questionRepository.findByQuestionPaperId(questionPaper.getId());

        List<QuestionResponse> response = questions.stream()
                .map(question -> new QuestionResponse(
                        question.getId(),
                        question.getQuestionNumber(),
                        question.getQuestion(),
                        question.getMarks(),
                        question.getPart(),
                        questionPaper.getId()
                ))
                .toList();

        return ResponseEntity.ok(response);
    }

    @GetMapping
    public ResponseEntity<List<QuestionPaperSummaryResponse>> getQuestionPapers() {
        User currentUser = currentUserService.getCurrentUser();

        List<QuestionPaperSummaryResponse> summaries = questionPaperRepository
                .findByUserId(currentUser.getId())
                .stream()
                .map(paper -> new QuestionPaperSummaryResponse(
                        paper.getId(),
                        paper.getFileName(),
                        questionRepository.countByQuestionPaperId(paper.getId()),
                        paper.getCreatedAt()
                ))
                .toList();

        return ResponseEntity.ok(summaries);
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Map<String, String>> deleteQuestionPaper(@PathVariable Long id) {
        User currentUser = currentUserService.getCurrentUser();
        QuestionPaper questionPaper = findOwnedPaperOrThrow(id, currentUser);

        // Preserve saved answers while detaching them from deleted questions
        List<Answer> linkedAnswers = answerRepository.findByQuestionEntityQuestionPaperId(id);
        for (Answer answer : linkedAnswers) {
            if (answer.getUser() == null) {
                answer.setUser(currentUser);
            }
            answer.setQuestionEntity(null);
        }
        if (!linkedAnswers.isEmpty()) {
            answerRepository.saveAll(linkedAnswers);
        }

        questionRepository.deleteByQuestionPaperId(id);
        questionPaperRepository.delete(questionPaper);

        return ResponseEntity.ok(Map.of("message", "Question paper deleted successfully."));
    }

    @PostMapping("/upload")
    @Transactional
    public ResponseEntity<QuestionPaperUploadResponse> uploadQuestionPaper(
            @RequestParam("file") MultipartFile file) {
        User currentUser = currentUserService.getCurrentUser();

        String extractedText = pdfService.extractText(file);
        List<Question> parsedQuestions = questionParserService.parseQuestions(extractedText);

        String safeFileName = pdfService.sanitizeFileName(file.getOriginalFilename());
        QuestionPaper questionPaper = questionPaperRepository.save(new QuestionPaper(safeFileName, currentUser));

        List<Question> savedDtos = new ArrayList<>();
        for (Question dtoQuestion : parsedQuestions) {
            com.exammate.backend.entity.Question savedEntity = questionRepository.save(
                    new com.exammate.backend.entity.Question(
                            dtoQuestion.getQuestionNumber(),
                            dtoQuestion.getQuestion(),
                            dtoQuestion.getMarks(),
                            dtoQuestion.getPart(),
                            questionPaper
                    )
            );
            savedDtos.add(new Question(
                    savedEntity.getId(),
                    savedEntity.getQuestionNumber(),
                    savedEntity.getQuestion(),
                    savedEntity.getMarks(),
                    savedEntity.getPart()
            ));
        }

        return ResponseEntity.ok(new QuestionPaperUploadResponse(
                questionPaper.getId(),
                questionPaper.getFileName(),
                savedDtos
        ));
    }

    private QuestionPaper findOwnedPaperOrThrow(Long id, User currentUser) {
        QuestionPaper questionPaper = questionPaperRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Question paper not found."));

        if (questionPaper.getUser() == null || !questionPaper.getUser().getId().equals(currentUser.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not authorized to access this question paper.");
        }

        return questionPaper;
    }
}
