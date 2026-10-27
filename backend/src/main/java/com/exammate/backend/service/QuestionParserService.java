package com.exammate.backend.service;

import com.exammate.backend.dto.Question;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class QuestionParserService {

    public List<Question> parseQuestions(String text) {

        List<Question> questions = new ArrayList<>();

        if (text == null || text.isBlank()) {
            return questions;
        }

        /*
         * The PDF contains two versions of the questions.
         *
         * We only parse the actual formatted question paper,
         * which starts from PART – A.
         */
        int partAIndex = findPartA(text);

        if (partAIndex == -1) {
            throw new RuntimeException(
                    "Could not find PART A in the question paper."
            );
        }

        String actualPaper =
                text.substring(partAIndex);

        String[] lines =
                actualPaper.split("\\R");

        String currentPart = null;
        String currentQuestionNumber = null;
        StringBuilder currentQuestion =
                new StringBuilder();

        int currentMarks = 0;

        for (String rawLine : lines) {

            String line = rawLine.trim();

            if (line.isEmpty()) {
                continue;
            }

            // -------------------------
            // PART A
            // -------------------------

            if (isPartA(line)) {

                saveQuestion(
                        questions,
                        currentQuestionNumber,
                        currentQuestion,
                        currentMarks,
                        currentPart
                );

                currentQuestionNumber = null;
                currentQuestion =
                        new StringBuilder();

                currentPart = "A";
                currentMarks = 2;

                continue;
            }

            // -------------------------
            // PART B
            // -------------------------

            if (isPartB(line)) {

                saveQuestion(
                        questions,
                        currentQuestionNumber,
                        currentQuestion,
                        currentMarks,
                        currentPart
                );

                currentQuestionNumber = null;
                currentQuestion =
                        new StringBuilder();

                currentPart = "B";
                currentMarks = 13;

                continue;
            }

            // -------------------------
            // PART C
            // -------------------------

            if (isPartC(line)) {

                saveQuestion(
                        questions,
                        currentQuestionNumber,
                        currentQuestion,
                        currentMarks,
                        currentPart
                );

                currentQuestionNumber = null;
                currentQuestion =
                        new StringBuilder();

                currentPart = "C";
                currentMarks = 10;

                continue;
            }

            // -------------------------
            // Detect question
            // -------------------------

            Pattern questionPattern =
                    Pattern.compile(
                            "^(\\d+(?:\\([a-zA-Z]\\))?)\\s+(.+)"
                    );

            Matcher matcher =
                    questionPattern.matcher(line);

            if (matcher.matches()) {

                // Save previous question
                saveQuestion(
                        questions,
                        currentQuestionNumber,
                        currentQuestion,
                        currentMarks,
                        currentPart
                );

                currentQuestionNumber =
                        matcher.group(1);

                currentQuestion =
                        new StringBuilder(
                                cleanQuestionText(
                                        matcher.group(2)
                                )
                        );

            } else {

                // Continuation line
                if (currentQuestionNumber != null) {

                    currentQuestion
                            .append(" ")
                            .append(line);
                }
            }
        }

        // Save final question
        saveQuestion(
                questions,
                currentQuestionNumber,
                currentQuestion,
                currentMarks,
                currentPart
        );

        return questions;
    }

    private int findPartA(String text) {

        int index =
                text.indexOf("PART – A");

        if (index == -1) {
            index = text.indexOf("PART - A");
        }

        if (index == -1) {
            index = text.indexOf("PART A");
        }

        return index;
    }

    private boolean isPartA(String line) {

        return line.contains("PART – A")
                || line.contains("PART - A")
                || line.equalsIgnoreCase("PART A");
    }

    private boolean isPartB(String line) {

        return line.contains("PART – B")
                || line.contains("PART - B")
                || line.equalsIgnoreCase("PART B");
    }

    private boolean isPartC(String line) {

        return line.contains("PART – C")
                || line.contains("PART - C")
                || line.equalsIgnoreCase("PART C");
    }
private String cleanQuestionText(String text) {

    String cleaned = text;

    // Remove CO / PO / BL metadata
    cleaned = cleaned.replaceAll(
            "\\s*CO\\d+\\s*PO\\d+\\s*\\d+\\s*or\\s*$",
            ""
    );

    cleaned = cleaned.replaceAll(
            "\\s*CO\\d+\\s*PO\\d+\\s*\\d+\\s*$",
            ""
    );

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

    // Normalize repeated whitespace
    cleaned = cleaned.replaceAll("\\s+", " ");

    return cleaned.trim();
}

    private void saveQuestion(
            List<Question> questions,
            String questionNumber,
            StringBuilder questionText,
            int marks,
            String part) {

        if (questionNumber == null ||
                questionText.length() == 0 ||
                part == null) {

            return;
        }

        String cleanedText =
                cleanQuestionText(
                        questionText.toString()
                );

        questions.add(
                new Question(
                        questionNumber,
                        cleanedText,
                        marks,
                        part
                )
        );
    }
}