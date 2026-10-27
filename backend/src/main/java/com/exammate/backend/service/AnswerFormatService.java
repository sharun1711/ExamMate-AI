package com.exammate.backend.service;

import org.springframework.stereotype.Service;

@Service
public class AnswerFormatService {

    public String enforceFormat(
            String answer,
            boolean includeDiagram,
            boolean includeTable,
            boolean includeExamples) {

        if (answer == null || answer.isBlank()) {
            return answer;
        }

        String result = answer;

        if (!includeTable) {
            result = removeMarkdownTables(result);
        }

        if (!includeDiagram) {
            result = removeDiagramBlocks(result);
        }

        if (!includeExamples) {
            result = removeExampleSections(result);
        }

        return cleanExtraBlankLines(result);
    }

    private String removeMarkdownTables(String text) {

        String[] lines = text.split("\\R");
        StringBuilder result = new StringBuilder();

        boolean insideTable = false;

        for (String line : lines) {

            String trimmed = line.trim();

            boolean isTableRow =
                    trimmed.startsWith("|")
                    && trimmed.endsWith("|");

            boolean isSeparatorRow =
                    trimmed.matches("^\\|?\\s*:?-+:?\\s*(\\|\\s*:?-+:?\\s*)+\\|?$");

            if (isTableRow || isSeparatorRow) {

                insideTable = true;
                continue;
            }

            if (insideTable && trimmed.isEmpty()) {
                insideTable = false;
                continue;
            }

            insideTable = false;

            result.append(line).append(System.lineSeparator());
        }

        return result.toString();
    }

    private String removeDiagramBlocks(String text) {

        String[] lines = text.split("\\R");
        StringBuilder result = new StringBuilder();

        boolean removingDiagram = false;

        for (String line : lines) {

            String lower = line.trim().toLowerCase();

            if (lower.contains("diagram")
                    || lower.contains("flowchart")
                    || lower.contains("ascii diagram")) {

                removingDiagram = true;
                continue;
            }

            if (removingDiagram) {

                if (line.trim().isEmpty()) {
                    removingDiagram = false;
                }

                continue;
            }

            result.append(line).append(System.lineSeparator());
        }

        return result.toString();
    }

    private String removeExampleSections(String text) {

        String[] lines = text.split("\\R");
        StringBuilder result = new StringBuilder();

        boolean removingExample = false;

        for (String line : lines) {

            String lower = line.trim().toLowerCase();

            if (lower.matches(
                    "^(example|examples|example:|examples:)\\s*$")) {

                removingExample = true;
                continue;
            }

            if (removingExample) {

                if (line.trim().isEmpty()) {
                    removingExample = false;
                }

                continue;
            }

            result.append(line).append(System.lineSeparator());
        }

        return result.toString();
    }

    private String cleanExtraBlankLines(String text) {

        return text
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }
}