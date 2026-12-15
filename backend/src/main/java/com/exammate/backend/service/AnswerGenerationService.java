package com.exammate.backend.service;

import com.exammate.backend.dto.AnswerRequest;
import com.exammate.backend.dto.AnswerResponse;
import com.exammate.backend.entity.Answer;
import com.exammate.backend.entity.Question;
import com.exammate.backend.entity.User;
import com.exammate.backend.exception.ApiException;
import com.exammate.backend.repository.AnswerRepository;
import com.exammate.backend.repository.QuestionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class AnswerGenerationService {

    private static final Logger log = LoggerFactory.getLogger(AnswerGenerationService.class);

    private final AIProviderFactory aiProviderFactory;
    private final AIModelRegistry aiModelRegistry;
    private final AnswerFormatService answerFormatService;
    private final AnswerRepository answerRepository;
    private final QuestionRepository questionRepository;

    public AnswerGenerationService(
            AIProviderFactory aiProviderFactory,
            AIModelRegistry aiModelRegistry,
            AnswerFormatService answerFormatService,
            AnswerRepository answerRepository,
            QuestionRepository questionRepository) {
        this.aiProviderFactory = aiProviderFactory;
        this.aiModelRegistry = aiModelRegistry;
        this.answerFormatService = answerFormatService;
        this.answerRepository = answerRepository;
        this.questionRepository = questionRepository;
    }

    public AnswerResponse generateAndSaveAnswer(AnswerRequest request, User currentUser) {
        Question questionEntity = null;
        if (request.getQuestionId() != null) {
            questionEntity = questionRepository.findByIdWithPaperAndUser(request.getQuestionId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Question not found."));

            if (questionEntity.getQuestionPaper() == null
                    || questionEntity.getQuestionPaper().getUser() == null
                    || !questionEntity.getQuestionPaper().getUser().getId().equals(currentUser.getId())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "You are not authorized to access this question.");
            }
        }

        String normalizedLength = (request.getExpectedLength() == null || request.getExpectedLength().isBlank())
                ? "3 pages"
                : request.getExpectedLength().trim();
        String normalizedLanguage = (request.getLanguage() == null || request.getLanguage().isBlank())
                ? "Simple English"
                : request.getLanguage().trim();

        String prompt = buildPrompt(request, normalizedLength, normalizedLanguage);

        AIProvider primaryProvider = aiProviderFactory.getProvider(request.getAiProvider());
        String usedProviderName = primaryProvider.getProviderName();
        String usedModel = aiModelRegistry.resolveModelForProvider(primaryProvider, request.getModel());
        boolean fallbackUsed = false;
        String rawAnswer;

        GenerationOutcome outcome = generateWithFallback(
                primaryProvider,
                usedModel,
                prompt,
                request.isAllowFallback()
        );
        usedProviderName = outcome.providerName();
        usedModel = outcome.model();
        fallbackUsed = outcome.fallbackUsed();
        rawAnswer = outcome.rawAnswer();

        String formattedAnswer = answerFormatService.enforceFormat(
                rawAnswer,
                request.isIncludeDiagram(),
                request.isIncludeTable(),
                request.isIncludeExamples()
        );

        Answer savedAnswer = answerRepository.save(new Answer(
                request.getQuestion().trim(),
                request.getMarks(),
                usedProviderName,
                usedModel,
                formattedAnswer,
                questionEntity,
                currentUser
        ));

        return new AnswerResponse(
                savedAnswer.getId(),
                savedAnswer.getQuestion(),
                savedAnswer.getMarks(),
                savedAnswer.getProvider(),
                savedAnswer.getModelUsed(),
                savedAnswer.getAnswer(),
                fallbackUsed,
                savedAnswer.getCreatedAt()
        );
    }

    private GenerationOutcome generateWithFallback(
            AIProvider primaryProvider,
            String primaryModel,
            String prompt,
            boolean allowFallback) {
        Set<String> attemptedProviders = new LinkedHashSet<>();
        attemptedProviders.add(primaryProvider.getProviderName().toLowerCase(Locale.ROOT));

        ApiException primaryFailure = null;
        try {
            String answer = invokeProvider(primaryProvider, primaryModel, prompt);
            return new GenerationOutcome(primaryProvider.getProviderName(), primaryModel, answer, false);
        } catch (ApiException ex) {
            primaryFailure = sanitizeApiException(ex);
        }

        if (!allowFallback || !isRecoverableForFallback(primaryFailure)) {
            throw primaryFailure;
        }

        List<AIProvider> fallbackCandidates = aiProviderFactory.getFallbackProviders(primaryProvider.getProviderName());
        if (fallbackCandidates.isEmpty()) {
            throw new ApiException(
                    primaryFailure.getStatus(),
                    primaryFailure.getMessage() + " No alternative AI providers are currently configured and available."
            );
        }

        List<ProviderFailure> failures = new ArrayList<>();
        failures.add(new ProviderFailure(safeDisplayName(primaryProvider), primaryFailure));

        for (AIProvider candidate : fallbackCandidates) {
            String candidateKey = candidate.getProviderName().toLowerCase(Locale.ROOT);
            if (!attemptedProviders.add(candidateKey) || !candidate.isConfigured()) {
                continue;
            }

            String fallbackModel = aiModelRegistry.resolveModelForProvider(candidate, null);
            log.info("Primary/previous provider failed; falling back to '{}' ({}).",
                    candidate.getProviderName(), fallbackModel);

            try {
                String fallbackAnswer = invokeProvider(candidate, fallbackModel, prompt);
                return new GenerationOutcome(candidate.getProviderName(), fallbackModel, fallbackAnswer, true);
            } catch (ApiException fallbackEx) {
                ApiException sanitized = sanitizeApiException(fallbackEx);
                log.warn("Fallback provider '{}' failed with status {}.",
                        candidate.getProviderName(), sanitized.getStatus().value());
                failures.add(new ProviderFailure(safeDisplayName(candidate), sanitized));
            }
        }

        HttpStatus aggregateStatus = resolveAggregateFailureStatus(failures);
        String summary = failures.stream()
                .map(failure -> failure.providerDisplayName() + ": " + describeFailureReason(failure.exception()))
                .collect(Collectors.joining("; "));

        throw new ApiException(
                aggregateStatus,
                "All available AI providers failed to generate an answer (" + summary + "). Please try again shortly."
        );
    }

    private String invokeProvider(AIProvider provider, String model, String prompt) {
        try {
            String answer = provider.generateAnswer(prompt, model);
            if (answer == null || answer.isBlank()) {
                throw new ApiException(
                        HttpStatus.BAD_GATEWAY,
                        safeDisplayName(provider) + " returned an empty response. Please try again."
                );
            }
            return answer;
        } catch (ApiException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("Provider '{}' threw unexpected {}: {}",
                    provider.getProviderName(), ex.getClass().getSimpleName(),
                    ProviderErrorSanitizer.sanitize(ex.getMessage()));
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "Unable to get a response from " + safeDisplayName(provider) + ". Please try again."
            );
        }
    }

    private boolean isRecoverableForFallback(ApiException ex) {
        HttpStatus status = ex.getStatus();
        return status == HttpStatus.TOO_MANY_REQUESTS
                || status == HttpStatus.REQUEST_TIMEOUT
                || status == HttpStatus.INTERNAL_SERVER_ERROR
                || status == HttpStatus.BAD_GATEWAY
                || status == HttpStatus.SERVICE_UNAVAILABLE
                || status == HttpStatus.GATEWAY_TIMEOUT;
    }

    private ApiException sanitizeApiException(ApiException ex) {
        String safeMessage = ProviderErrorSanitizer.sanitize(ex.getMessage());
        if (safeMessage.isBlank()) {
            safeMessage = "AI provider failed (" + describeFailureReason(ex) + ").";
        }
        return safeMessage.equals(ex.getMessage()) ? ex : new ApiException(ex.getStatus(), safeMessage);
    }

    private HttpStatus resolveAggregateFailureStatus(List<ProviderFailure> failures) {
        boolean allRateLimited = failures.stream()
                .allMatch(f -> f.exception().getStatus() == HttpStatus.TOO_MANY_REQUESTS);
        if (allRateLimited) {
            return HttpStatus.TOO_MANY_REQUESTS;
        }
        boolean allTimedOut = failures.stream()
                .allMatch(f -> f.exception().getStatus() == HttpStatus.GATEWAY_TIMEOUT
                        || f.exception().getStatus() == HttpStatus.REQUEST_TIMEOUT);
        if (allTimedOut) {
            return HttpStatus.GATEWAY_TIMEOUT;
        }
        return HttpStatus.SERVICE_UNAVAILABLE;
    }

    private String describeFailureReason(ApiException ex) {
        return switch (ex.getStatus()) {
            case TOO_MANY_REQUESTS -> "rate limit or quota reached";
            case REQUEST_TIMEOUT, GATEWAY_TIMEOUT -> "request timed out";
            case SERVICE_UNAVAILABLE -> "service unavailable";
            case INTERNAL_SERVER_ERROR, BAD_GATEWAY -> "provider error";
            default -> "request failed";
        };
    }

    private String safeDisplayName(AIProvider provider) {
        String displayName = provider.getDisplayName();
        return (displayName != null && !displayName.isBlank()) ? displayName : provider.getProviderName();
    }

    private record GenerationOutcome(String providerName, String model, String rawAnswer, boolean fallbackUsed) {
    }

    private record ProviderFailure(String providerDisplayName, ApiException exception) {
    }

    private String buildPrompt(AnswerRequest request, String expectedLength, String language) {
        return """
                You are ExamMate AI, an expert college examination answer assistant.

                Generate a high-quality answer that a college student can directly
                study and write in a university examination.

                ==================================================
                QUESTION
                ==================================================
                %s

                ==================================================
                EXAM REQUIREMENTS
                ==================================================

                Marks: %d

                Expected Length: %s

                Language: %s

                Include Diagram: %s

                Include Table: %s

                Include Examples: %s


                ==================================================
                PRIORITY OF REQUIREMENTS
                ==================================================

                Follow these priorities:

                1. Answer the exact question correctly.
                2. Match the requested marks.
                3. Follow the requested language.
                4. Follow the requested approximate answer length.
                5. Include requested diagrams, tables and examples.

                Marks are the primary indicator of answer depth.

                Never make a short-mark answer unnecessarily long simply because
                a larger page count was selected.

                Never make a high-mark answer too short simply because the page
                count is small.


                ==================================================
                MARK-BASED ANSWER DEPTH
                ==================================================

                For 2 marks:
                - Give a very concise answer.
                - Directly answer the question.
                - Give a clear definition or main point.
                - Include only the most important supporting point(s).
                - Keep the answer approximately 40-80 words when appropriate.
                - Do not add a conclusion unless specifically required.
                - Do not create multiple sections.
                - Do not add advantages, limitations or applications unless essential.
                - Do not add long examples.
                - Never add a table or diagram unless explicitly requested.

                For 5 marks:
                - Give a moderate explanation.
                - Use a clear definition/introduction.
                - Include important points or steps.
                - Use headings or bullets where useful.
                - Include an example when relevant.

                For 8-10 marks:
                - Give a detailed examination answer.
                - Include introduction or definition.
                - Use multiple headings/subheadings where appropriate.
                - Explain important concepts clearly.
                - Include steps, classifications, advantages/disadvantages,
                  applications or examples when relevant.
                - Use a diagram or table only when requested.

                For 13-16 marks:
                - Give a comprehensive university examination answer.
                - Start with an introduction or definition.
                - Explain the topic systematically.
                - Use suitable headings and subheadings.
                - Cover important concepts, components, steps and classifications.
                - Include relevant examples.
                - Include requested diagrams and tables.
                - Include formulas, algorithms or code when relevant.
                - Include advantages, limitations and applications when relevant.
                - End with a clear conclusion.


                ==================================================
                APPROXIMATE ANSWER LENGTH
                ==================================================

                Treat the selected page count as an approximate handwritten
                examination-answer length.

                Use these approximate targets:

                1 page  = approximately 250-350 words
                2 pages = approximately 500-700 words
                3 pages = approximately 750-1000 words
                4 pages = approximately 1000-1300 words
                5 pages = approximately 1300-1600 words

                These are approximate targets, not strict limits.

                If the requested marks require a shorter answer, prioritize
                the marks over the page count.

                If the requested marks support a longer answer, use the requested
                page count to determine the amount of useful detail.

                Never increase length through meaningless repetition.


                ==================================================
                HOW TO INCREASE LENGTH CORRECTLY
                ==================================================

                When a longer answer is appropriate, increase depth using useful
                academic content such as:

                - Detailed explanations
                - Additional important points
                - Step-by-step procedures
                - Classifications
                - Comparisons
                - Relevant examples
                - Applications
                - Advantages
                - Limitations
                - Formulas
                - Algorithms
                - Tables
                - Requested diagrams
                - Practical observations
                - Conclusion

                Do not repeat the same idea using different sentences merely
                to increase word count.


                ==================================================
                EXAMINATION WRITING STYLE
                ==================================================

                Write like a strong college examination answer.

                Prefer:

                - Clear definitions
                - Short explanatory paragraphs
                - Numbered points
                - Bullet points
                - Headings
                - Subheadings
                - Relevant examples
                - Simple technical explanations
                - Important keywords
                - Clear conclusion

                Avoid:

                - Conversational language
                - "As an AI..."
                - Meta commentary
                - Talking about these instructions
                - Excessive filler
                - Unnecessary repetition
                - Overly academic or research-paper language
                - Unrelated information


                ==================================================
                LANGUAGE
                ==================================================

                Use the requested language:

                %s

                If Simple English is selected:

                - Use simple and easy-to-understand English.
                - Keep necessary technical terminology.
                - Explain difficult technical terms briefly.
                - Prefer clear sentences over complicated sentences.


                ==================================================
                DIAGRAM RULE
                ==================================================

                Include Diagram = %s

                If Include Diagram = true:
                - Include a useful examination-friendly diagram.
                - Use simple text/ASCII format.
                - Use arrows, boxes or indentation.
                - Give the diagram a suitable title.
                - Make it easy for a student to reproduce in an examination.
                - Do NOT use Mermaid syntax.
                - Do NOT include CSS, colors or styling instructions.

                If Include Diagram = false:
                - NEVER generate a diagram.
                - Do not generate ASCII diagrams.
                - Do not generate Mermaid diagrams.
                - Do not generate flowcharts.

                ==================================================
                TABLE RULE
                ==================================================

                Include Table = %s

                If Include Table = true:
                - Include a useful Markdown table when appropriate.
                - Use tables for comparisons, classifications, features,
                  advantages/limitations or structured information.

                If Include Table = false:
                - NEVER generate a table.
                - Do not generate Markdown tables.
                - Do not create tables even if a table would be useful.


                ==================================================
                EXAMPLE RULE
                ==================================================

                Include Examples = %s

                If Include Examples = true:
                - Include relevant examples.
                - Examples must directly support the question.
                - Prefer simple academic or practical examples.
                - Do not invent unsupported statistics or measurements.

                If Include Examples = false:
                - NEVER generate an example.
                - Do not include hypothetical examples.
                - Do not include practical examples.


                ==================================================
                PROGRAMMING QUESTIONS
                ==================================================

                If the question asks for programming or code:

                1. Explain the approach.
                2. Provide complete runnable code.
                3. Explain important parts of the code.
                4. Provide sample input/output when appropriate.
                5. Use Markdown code blocks.
                6. Keep the solution focused on the exact question.


                ==================================================
                THEORY QUESTIONS
                ==================================================

                For theory questions, use an appropriate structure such as:

                1. Introduction / Definition
                2. Main Concept
                3. Types / Components / Steps
                4. Explanation
                5. Example
                6. Diagram
                7. Advantages / Limitations
                8. Applications
                9. Conclusion

                Do not force every section when it is not relevant.

                Only include sections that make sense for the question.


                ==================================================
                MULTIPLE-PART QUESTIONS
                ==================================================

                If the question contains multiple parts:

                - Answer every part.
                - Clearly separate each part.
                - Give appropriate depth to each part.
                - Do not ignore any sub-question.


                ==================================================
                ACCURACY RULE
                ==================================================

                Answer the exact question.

                Do not introduce unrelated topics.

                Do not invent facts, statistics, experimental results or
                technical requirements.

                If an example is needed, prefer a simple and well-established
                example.


                ==================================================
                ABSOLUTE FORMAT RESTRICTIONS
                ==================================================

                These rules are mandatory and override any preference to make
                the answer more detailed or visually organized.

                If Include Diagram = false:
                NEVER generate any diagram, flowchart, ASCII diagram or Mermaid diagram.

                If Include Table = false:
                NEVER generate any table or Markdown table.

                If Include Examples = false:
                NEVER generate any example.

                Do not override these settings based on your own judgment.

                The user's selected format options must always be obeyed.

                ==================================================
                FINAL OUTPUT
                ==================================================

                Generate ONLY the final examination answer.

                Do not mention these instructions.
                Do not describe your reasoning.
                """.formatted(
                request.getQuestion().trim(),
                request.getMarks(),
                expectedLength,
                language,
                request.isIncludeDiagram(),
                request.isIncludeTable(),
                request.isIncludeExamples(),
                language,
                request.isIncludeDiagram(),
                request.isIncludeTable(),
                request.isIncludeExamples()
        );
    }
}
