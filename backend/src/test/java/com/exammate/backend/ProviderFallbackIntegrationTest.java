package com.exammate.backend;

import com.exammate.backend.entity.Answer;
import com.exammate.backend.exception.ApiException;
import com.exammate.backend.repository.AnswerRepository;
import com.exammate.backend.service.AnthropicService;
import com.exammate.backend.service.GeminiService;
import com.exammate.backend.service.GroqService;
import com.exammate.backend.service.HunyuanService;
import com.exammate.backend.service.KimiService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.Filter;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:exammate_fallback_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
class ProviderFallbackIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private Filter springSecurityFilterChain;

    @Autowired
    private AnswerRepository answerRepository;

    @MockitoBean
    private GeminiService geminiService;

    @MockitoBean
    private GroqService groqService;

    @MockitoBean
    private AnthropicService anthropicService;

    @MockitoBean
    private KimiService kimiService;

    @MockitoBean
    private HunyuanService hunyuanService;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();

        when(geminiService.getProviderName()).thenReturn("gemini");
        when(geminiService.getDisplayName()).thenReturn("Google Gemini");
        when(geminiService.getDefaultModel()).thenReturn("gemini-3.8-flash");
        when(geminiService.isConfigured()).thenReturn(true);

        when(groqService.getProviderName()).thenReturn("groq");
        when(groqService.getDisplayName()).thenReturn("Groq");
        when(groqService.getDefaultModel()).thenReturn("openai/gpt-oss-120b");
        when(groqService.isConfigured()).thenReturn(true);

        when(anthropicService.getProviderName()).thenReturn("anthropic");
        when(anthropicService.getDisplayName()).thenReturn("Anthropic Claude");
        when(anthropicService.getDefaultModel()).thenReturn("claude-sonnet-5-5");
        when(anthropicService.isConfigured()).thenReturn(false);

        when(kimiService.getProviderName()).thenReturn("kimi");
        when(kimiService.getDisplayName()).thenReturn("Moonshot AI (Kimi)");
        when(kimiService.getDefaultModel()).thenReturn("kimi-k3.1-pro");
        when(kimiService.isConfigured()).thenReturn(false);

        when(hunyuanService.getProviderName()).thenReturn("hunyuan");
        when(hunyuanService.getDisplayName()).thenReturn("Tencent Hunyuan");
        when(hunyuanService.getDefaultModel()).thenReturn("hunyuan-turbos-latest");
        when(hunyuanService.isConfigured()).thenReturn(false);
    }

    @Test
    void geminiAndGroqManualSelectionsSucceedWithoutUnnecessaryFallback() throws Exception {
        String token = registerAndLogin("success." + System.nanoTime() + "@example.com");
        long initialCount = answerRepository.count();

        when(geminiService.generateAnswer(anyString(), eq("gemini-4-hydrogen")))
                .thenReturn("## Binary Search\nDivide and conquer search.");
        when(groqService.generateAnswer(anyString(), eq("qwen/qwen3.8-27b")))
                .thenReturn("## Quick Sort\nPartition-based sorting algorithm.");

        mockMvc.perform(post("/api/answers/generate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "question": "Explain Binary Search.",
                                  "marks": 5,
                                  "aiProvider": "gemini",
                                  "model": "gemini-4-hydrogen"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("gemini"))
                .andExpect(jsonPath("$.model").value("gemini-4-hydrogen"))
                .andExpect(jsonPath("$.fallbackUsed").value(false));

        mockMvc.perform(post("/api/answers/generate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "question": "Explain Quick Sort.",
                                  "marks": 8,
                                  "aiProvider": "groq",
                                  "model": "qwen/qwen3.8-27b"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("groq"))
                .andExpect(jsonPath("$.model").value("qwen/qwen3.8-27b"))
                .andExpect(jsonPath("$.fallbackUsed").value(false));

        assertEquals(initialCount + 2, answerRepository.count());
        verify(geminiService, times(1)).generateAnswer(anyString(), eq("gemini-4-hydrogen"));
        verify(groqService, times(1)).generateAnswer(anyString(), eq("qwen/qwen3.8-27b"));
    }

    @Test
    void fallbackPreservesPaperContextFormattingSessionAndSavesSingleAnswer() throws Exception {
        String token = registerAndLogin("paper.fallback." + System.nanoTime() + "@example.com");

        byte[] pdfBytes = createSamplePdf(List.of("PART - A", "1 Explain deadlock prevention."));
        MockMultipartFile pdfFile = new MockMultipartFile("file", "os.pdf", "application/pdf", pdfBytes);

        MvcResult uploadResult = mockMvc.perform(multipart("/api/question-paper/upload")
                        .file(pdfFile)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode uploadJson = objectMapper.readTree(uploadResult.getResponse().getContentAsString());
        long questionId = uploadJson.get("questions").get(0).get("id").asLong();

        when(geminiService.generateAnswer(anyString(), eq("gemini-4-carbon")))
                .thenThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Gemini temporarily unavailable."));
        when(groqService.generateAnswer(anyString(), eq("openai/gpt-oss-120b")))
                .thenReturn("""
                        ## Deadlock Prevention
                        Eliminate one of the four Coffman conditions.

                        | Condition | Strategy |
                        | --- | --- |
                        | Hold and Wait | Request all resources at once |

                        Summary conclusion.
                        """);

        long countBefore = answerRepository.count();

        // Omit allowFallback to verify automatic fallback defaults to enabled
        MvcResult response = mockMvc.perform(post("/api/answers/generate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "questionId": %d,
                                  "question": "Explain deadlock prevention.",
                                  "marks": 13,
                                  "expectedLength": "3 pages",
                                  "language": "Simple English",
                                  "aiProvider": "gemini",
                                  "model": "gemini-4-carbon",
                                  "includeDiagram": false,
                                  "includeTable": false,
                                  "includeExamples": true
                                }
                                """.formatted(questionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("groq"))
                .andExpect(jsonPath("$.model").value("openai/gpt-oss-120b"))
                .andExpect(jsonPath("$.fallbackUsed").value(true))
                .andReturn();

        long answerId = objectMapper.readTree(response.getResponse().getContentAsString()).get("id").asLong();
        assertEquals(countBefore + 1, answerRepository.count());

        Answer saved = answerRepository.findByIdWithOwnership(answerId).orElseThrow();
        assertEquals("groq", saved.getProvider());
        assertEquals("openai/gpt-oss-120b", saved.getModelUsed());
        assertNotNull(saved.getQuestionEntity());
        assertEquals(questionId, saved.getQuestionEntity().getId());
        assertFalse(saved.getAnswer().contains("| Condition | Strategy |"));
        assertTrue(saved.getAnswer().contains("Deadlock Prevention"));

        verify(geminiService, times(1)).generateAnswer(anyString(), eq("gemini-4-carbon"));
        verify(groqService, times(1)).generateAnswer(anyString(), eq("openai/gpt-oss-120b"));
        verify(anthropicService, never()).generateAnswer(anyString(), anyString());
        verify(kimiService, never()).generateAnswer(anyString(), anyString());
        verify(hunyuanService, never()).generateAnswer(anyString(), anyString());
    }

    @Test
    void timeoutOnGroqFallsBackToGeminiAndMultiHopSkipsUnconfigured() throws Exception {
        String token = registerAndLogin("timeout.fallback." + System.nanoTime() + "@example.com");

        when(groqService.generateAnswer(anyString(), eq("openai/gpt-oss-120b")))
                .thenThrow(new ApiException(HttpStatus.GATEWAY_TIMEOUT, "Timed out connecting to Groq."));
        when(geminiService.generateAnswer(anyString(), eq("gemini-3.8-flash")))
                .thenReturn("## Paging\nPaging divides memory into fixed-size frames.");

        long countBefore = answerRepository.count();

        mockMvc.perform(post("/api/answers/generate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "question": "Explain paging in OS.",
                                  "marks": 8,
                                  "aiProvider": "groq",
                                  "allowFallback": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("gemini"))
                .andExpect(jsonPath("$.model").value("gemini-3.8-flash"))
                .andExpect(jsonPath("$.fallbackUsed").value(true));

        assertEquals(countBefore + 1, answerRepository.count());

        // Now enable Anthropic too and verify multi-hop fallback: Gemini (429) -> Groq (500) -> Anthropic (200)
        when(anthropicService.isConfigured()).thenReturn(true);
        when(geminiService.generateAnswer(anyString(), anyString()))
                .thenThrow(new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Gemini quota reached."));
        when(groqService.generateAnswer(anyString(), anyString()))
                .thenThrow(new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Groq internal server error."));
        when(anthropicService.generateAnswer(anyString(), eq("claude-sonnet-5-5")))
                .thenReturn("## Paging\nAnswered by Claude fallback.");

        mockMvc.perform(post("/api/answers/generate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "question": "Explain segmentation in OS.",
                                  "marks": 8,
                                  "aiProvider": "gemini",
                                  "allowFallback": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("anthropic"))
                .andExpect(jsonPath("$.model").value("claude-sonnet-5-5"))
                .andExpect(jsonPath("$.fallbackUsed").value(true));

        assertEquals(countBefore + 2, answerRepository.count());
    }

    @Test
    void allProvidersFailReturnsClearSafeErrorAndSavesNoDuplicateOrPartialAnswer() throws Exception {
        String token = registerAndLogin("allfail." + System.nanoTime() + "@example.com");
        long countBefore = answerRepository.count();

        // Include a simulated sensitive runtime exception on primary and timeout on fallback
        when(geminiService.generateAnswer(anyString(), anyString()))
                .thenThrow(new RuntimeException("Upstream failed with key=AIzaSySensitiveDummyKey123456789"));
        when(groqService.generateAnswer(anyString(), anyString()))
                .thenThrow(new ApiException(HttpStatus.GATEWAY_TIMEOUT, "Timed out with Bearer gsk_secret_token_987654321"));

        MvcResult result = mockMvc.perform(post("/api/answers/generate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "question": "Explain ACID properties.",
                                  "marks": 10,
                                  "aiProvider": "gemini",
                                  "allowFallback": true
                                }
                                """))
                .andExpect(status().isServiceUnavailable())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertTrue(body.contains("All available AI providers failed"));
        assertTrue(body.contains("Google Gemini"));
        assertTrue(body.contains("Groq"));
        assertFalse(body.contains("AIzaSySensitiveDummyKey123456789"));
        assertFalse(body.contains("gsk_secret_token_987654321"));
        assertEquals(countBefore, answerRepository.count());

        verify(geminiService, times(1)).generateAnswer(anyString(), anyString());
        verify(groqService, times(1)).generateAnswer(anyString(), anyString());
    }

    @Test
    void allProvidersRateLimitedReturns429AndAllUnavailableReturnsClearError() throws Exception {
        String token = registerAndLogin("ratelimit.all." + System.nanoTime() + "@example.com");
        long countBefore = answerRepository.count();

        when(geminiService.generateAnswer(anyString(), anyString()))
                .thenThrow(new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Gemini rate limit reached."));
        when(groqService.generateAnswer(anyString(), anyString()))
                .thenThrow(new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Groq rate limit reached."));

        mockMvc.perform(post("/api/answers/generate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "question": "Explain CAP theorem.",
                                  "marks": 10,
                                  "aiProvider": "gemini",
                                  "allowFallback": true
                                }
                                """))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("All available AI providers failed")));

        // When no alternative provider is configured at all
        when(groqService.isConfigured()).thenReturn(false);

        mockMvc.perform(post("/api/answers/generate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "question": "Explain CAP theorem.",
                                  "marks": 10,
                                  "aiProvider": "gemini",
                                  "allowFallback": true
                                }
                                """))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("No alternative AI providers")));

        assertEquals(countBefore, answerRepository.count());
    }

    private String registerAndLogin(String email) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Fallback Tester","email":"%s","password":"password123"}
                                """.formatted(email)))
                .andExpect(status().isCreated());

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"password123"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    private byte[] createSamplePdf(List<String> lines) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(doc, page)) {
                stream.beginText();
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                stream.newLineAtOffset(50, 720);
                for (String line : lines) {
                    stream.showText(line);
                    stream.newLineAtOffset(0, -18);
                }
                stream.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }
}
