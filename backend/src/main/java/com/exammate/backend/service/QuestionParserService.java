package com.exammate.backend.service;

import com.exammate.backend.dto.Question;
import com.exammate.backend.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class QuestionParserService {

    private static final Pattern PART_A_PATTERN = Pattern.compile("(?i).*\\b(?:PART|SECTION)\\s*[–—-]?\\s*A\\b.*");
    private static final Pattern PART_B_PATTERN = Pattern.compile("(?i).*\\b(?:PART|SECTION)\\s*[–—-]?\\s*B\\b.*");
    private static final Pattern PART_C_PATTERN = Pattern.compile("(?i).*\\b(?:PART|SECTION)\\s*[–—-]?\\s*C\\b.*");

    private static final Pattern QUESTION_START_PATTERN = Pattern.compile(
            "^(?:Q\\.?\\s*)?(\\d+(?:\\s*\\([a-zA-Z0-9]+\\))?)\\s*[.):-]?\\s+(.+)$"
    );

    private static final Pattern INLINE_MARKS_PATTERN = Pattern.compile(
            "(?i)(?:\\(|\\[)\\s*(\\d{1,2})\\s*(?:marks?|m)\\s*(?:\\)|\\])"
    );

    public List<Question> parseQuestions(String text) {
        if (text == null || text.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The uploaded document has no text to parse.");
        }

        int partAIndex = findPartA(text);
        List<Question> questions = partAIndex >= 0
                ? parseStructuredParts(text.substring(partAIndex))
                : parseGeneralNumberedQuestions(text);

        if (questions.isEmpty() && partAIndex >= 0) {
            questions = parseGeneralNumberedQuestions(text);
        }

        if (questions.isEmpty()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Could not detect numbered questions in the uploaded PDF. Try a standard numbered question paper or enter questions manually."
            );
        }

        return questions;
    }

    private List<Question> parseStructuredParts(String actualPaper) {
        List<Question> questions = new ArrayList<>();
        String[] lines = actualPaper.split("\\R");

        String currentPart = null;
        String currentQuestionNumber = null;
        StringBuilder currentQuestion = new StringBuilder();
        int currentMarks = 0;

        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty()) {
                continue;
            }

            if (isPartA(line)) {
                saveQuestion(questions, currentQuestionNumber, currentQuestion, currentMarks, currentPart);
                currentQuestionNumber = null;
                currentQuestion = new StringBuilder();
                currentPart = "A";
                currentMarks = 2;
                continue;
            }

            if (isPartB(line)) {
                saveQuestion(questions, currentQuestionNumber, currentQuestion, currentMarks, currentPart);
                currentQuestionNumber = null;
                currentQuestion = new StringBuilder();
                currentPart = "B";
                currentMarks = 13;
                continue;
            }

            if (isPartC(line)) {
                saveQuestion(questions, currentQuestionNumber, currentQuestion, currentMarks, currentPart);
                currentQuestionNumber = null;
                currentQuestion = new StringBuilder();
                currentPart = "C";
                currentMarks = 10;
                continue;
            }

            Matcher matcher = QUESTION_START_PATTERN.matcher(line);
            if (matcher.matches() && currentPart != null) {
                saveQuestion(questions, currentQuestionNumber, currentQuestion, currentMarks, currentPart);
                currentQuestionNumber = matcher.group(1).replaceAll("\\s+", "");
                currentQuestion = new StringBuilder(cleanQuestionText(matcher.group(2)));
            } else if (currentQuestionNumber != null) {
                currentQuestion.append(" ").append(line);
            }
        }

        saveQuestion(questions, currentQuestionNumber, currentQuestion, currentMarks, currentPart);
        return questions;
    }

    private List<Question> parseGeneralNumberedQuestions(String text) {
        List<Question> questions = new ArrayList<>();
        String[] lines = text.split("\\R");

        String currentQuestionNumber = null;
        StringBuilder currentQuestion = new StringBuilder();
        int currentMarks = 10;

        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty()) {
                continue;
            }

            Matcher matcher = QUESTION_START_PATTERN.matcher(line);
            if (matcher.matches()) {
                saveQuestion(questions, currentQuestionNumber, currentQuestion, currentMarks, "General");
                currentQuestionNumber = matcher.group(1).replaceAll("\\s+", "");
                String body = matcher.group(2);
                currentMarks = extractInlineMarks(body, 10);
                currentQuestion = new StringBuilder(cleanQuestionText(body));
            } else if (currentQuestionNumber != null) {
                currentMarks = extractInlineMarks(line, currentMarks);
                currentQuestion.append(" ").append(line);
            }
        }

        saveQuestion(questions, currentQuestionNumber, currentQuestion, currentMarks, "General");
        return questions;
    }

    private int extractInlineMarks(String text, int fallbackMarks) {
        Matcher marksMatcher = INLINE_MARKS_PATTERN.matcher(text);
        if (marksMatcher.find()) {
            try {
                int parsed = Integer.parseInt(marksMatcher.group(1));
                if (parsed >= 1 && parsed <= 100) {
                    return parsed;
                }
            } catch (NumberFormatException ignored) {
                // Keep fallback marks
            }
        }
        return fallbackMarks;
    }

    private int findPartA(String text) {
        String[] lines = text.split("\\R");
        int offset = 0;
        for (String line : lines) {
            if (isPartA(line.trim())) {
                return offset;
            }
            offset += line.length() + 1;
        }

        String upper = text.toUpperCase(Locale.ROOT);
        int idx = upper.indexOf("PART – A");
        if (idx == -1) idx = upper.indexOf("PART - A");
        if (idx == -1) idx = upper.indexOf("PART A");
        return idx;
    }

    private boolean isPartA(String line) {
        return PART_A_PATTERN.matcher(line).matches();
    }

    private boolean isPartB(String line) {
        return PART_B_PATTERN.matcher(line).matches();
    }

    private boolean isPartC(String line) {
        return PART_C_PATTERN.matcher(line).matches();
    }

    private String cleanQuestionText(String text) {
        String cleaned = text;

        // Remove CO / PO / BL metadata
        cleaned = cleaned.replaceAll("\\s*CO\\d+\\s*PO\\d+\\s*\\d+\\s*or\\s*$", "");
        cleaned = cleaned.replaceAll("\\s*CO\\d+\\s*PO\\d+\\s*\\d+\\s*$", "");

        // Remove unwanted trailing "or"
        cleaned = cleaned.replaceAll("\\s+or\\s*$", "");

        // Fix known PDF text-extraction spacing artifacts
        cleaned = cleaned.replaceAll("(?i)missing(?=sales)", "missing ");
        cleaned = cleaned.replaceAll("(?i)sales(?=reports)", "sales ");
        cleaned = cleaned.replaceAll("(?i)records(?=contain)", "records ");
        cleaned = cleaned.replaceAll("(?i)pivot\\(\\)(?=and)", "pivot() ");
        cleaned = cleaned.replaceAll("(?i)some(?=traffic)", "some ");
        cleaned = cleaned.replaceAll("(?i)in(?=python)", "in ");
        cleaned = cleaned.replaceAll("(?i)by(?=vehicle)", "by ");

        cleaned = cleaned.replaceAll("\\s+", " ");
        return cleaned.trim();
    }

    private void saveQuestion(
            List<Question> questions,
            String questionNumber,
            StringBuilder questionText,
            int marks,
            String part) {

        if (questionNumber == null || questionText.length() == 0 || part == null) {
            return;
        }

        String cleanedText = cleanQuestionText(questionText.toString());
        if (cleanedText.isEmpty()) {
            return;
        }

        questions.add(new Question(questionNumber, cleanedText, marks, part));
    }
}
