package com.exammate.backend;

import com.exammate.backend.exception.ApiException;
import com.exammate.backend.service.AIProvider;
import com.exammate.backend.service.AIProviderFactory;
import com.exammate.backend.service.AnthropicService;
import com.exammate.backend.service.AnswerFormatService;
import com.exammate.backend.service.GeminiService;
import com.exammate.backend.service.GroqService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AIProviderFactoryAndFormatTest {

    @Test
    void providerFactorySelectsProvidersAndRejectsUnknown() {
        GeminiService gemini = new GeminiService("", "gemini-3.8-flash");
        GroqService groq = new GroqService("test-key", "openai/gpt-oss-120b");
        AIProviderFactory factory = new AIProviderFactory(gemini, groq);

        assertSame(gemini, factory.getProvider("gemini"));
        assertSame(gemini, factory.getProvider(null));
        assertSame(groq, factory.getProvider("GROQ"));
        assertFalse(gemini.isConfigured());
        assertTrue(groq.isConfigured());
        assertTrue(factory.getFallbackProvider("gemini").isPresent());
        assertTrue(factory.getFallbackProvider("groq").isEmpty());

        ApiException ex = assertThrows(ApiException.class, () -> factory.getProvider("unknown"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    void unconfiguredProviderThrowsServiceUnavailable() {
        GeminiService gemini = new GeminiService("", "gemini-3.8-flash");
        ApiException ex = assertThrows(ApiException.class, () -> gemini.generateAnswer("Explain OS"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
    }

    @Test
    void fallbackProvidersListExcludesPrimaryAndUnconfiguredWithoutDuplicates() {
        GeminiService gemini = new GeminiService("gem-key", "gemini-3.8-flash");
        GroqService groq = new GroqService("groq-key", "openai/gpt-oss-120b");
        AnthropicService anthropic = new AnthropicService("", "claude-sonnet-5-5");
        AIProviderFactory factory = new AIProviderFactory(List.of(gemini, groq, anthropic, groq));

        List<AIProvider> fromGemini = factory.getFallbackProviders("gemini");
        assertEquals(1, fromGemini.size());
        assertEquals("groq", fromGemini.get(0).getProviderName());

        List<AIProvider> fromAnthropic = factory.getFallbackProviders("claude");
        assertEquals(2, fromAnthropic.size());
        assertEquals("gemini", fromAnthropic.get(0).getProviderName());
        assertEquals("groq", fromAnthropic.get(1).getProviderName());
    }

    @Test
    void answerFormatServiceRemovesDisabledTables() {
        AnswerFormatService formatService = new AnswerFormatService();
        String raw = """
                ## Definition
                Normalization organizes data.

                | Form | Rule |
                | --- | --- |
                | 1NF | Atomic values |

                Conclusion here.
                """;
        String cleaned = formatService.enforceFormat(raw, true, false, true);
        assertFalse(cleaned.contains("| Form | Rule |"));
        assertTrue(cleaned.contains("Normalization organizes data."));
        assertTrue(cleaned.contains("Conclusion here."));
    }
}
