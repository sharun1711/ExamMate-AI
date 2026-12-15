package com.exammate.backend;

import com.exammate.backend.exception.ApiException;
import com.exammate.backend.service.GeminiService;
import com.exammate.backend.service.GroqService;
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
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:exammate_flow_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
class AuthorizationAndAnswerFlowIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private Filter springSecurityFilterChain;

    @MockitoBean
    private GeminiService geminiService;

    @MockitoBean
    private GroqService groqService;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();

        when(geminiService.getProviderName()).thenReturn("gemini");
        when(geminiService.getDefaultModel()).thenReturn("gemini-3.8-flash");
        when(geminiService.isConfigured()).thenReturn(true);
        when(groqService.getProviderName()).thenReturn("groq");
        when(groqService.getDefaultModel()).thenReturn("openai/gpt-oss-120b");
        when(groqService.isConfigured()).thenReturn(true);
    }

    @Test
    void userOwnership403ManualGenerationUpdateAndPaperDeletionFlow() throws Exception {
        String tokenA = registerAndLogin("usera." + System.nanoTime() + "@example.com", "User A");
        String tokenB = registerAndLogin("userb." + System.nanoTime() + "@example.com", "User B");

        when(groqService.generateAnswer(anyString(), anyString())).thenReturn("## Answer\nNormalized schema reduces redundancy.");

        // 1. Manual question generation (questionId = null) works and saves to history
        MvcResult manualGen = mockMvc.perform(post("/api/answers/generate")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "question": "Explain 3NF in DBMS.",
                                  "marks": 10,
                                  "expectedLength": "2 pages",
                                  "language": "Simple English",
                                  "aiProvider": "groq",
                                  "model": "qwen/qwen3.8-27b",
                                  "includeDiagram": false,
                                  "includeTable": true,
                                  "includeExamples": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.provider").value("groq"))
                .andExpect(jsonPath("$.model").value("qwen/qwen3.8-27b"))
                .andReturn();

        long manualAnswerId = objectMapper.readTree(manualGen.getResponse().getContentAsString()).get("id").asLong();

        // 2. User B cannot view, update, or delete User A's answer -> HTTP 403
        mockMvc.perform(get("/api/answers/" + manualAnswerId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/answers/" + manualAnswerId)
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"Hacked edit\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/answers/" + manualAnswerId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        // 3. User A can view, update, and delete their own answer
        mockMvc.perform(get("/api/answers/" + manualAnswerId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.question").value("Explain 3NF in DBMS."));

        mockMvc.perform(put("/api/answers/" + manualAnswerId)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"## Updated Answer\\nRefined 3NF explanation.\",\"marks\":13}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.marks").value(13))
                .andExpect(jsonPath("$.answer").value("## Updated Answer\nRefined 3NF explanation."));

        // 4. Upload PDF paper for User A -> verify User entity/password not exposed in GET /api/question-paper
        byte[] pdfBytes = createSamplePdf(List.of("PART - A", "1 Define primary key."));
        MockMultipartFile pdfFile = new MockMultipartFile("file", "dbms.pdf", "application/pdf", pdfBytes);

        MvcResult uploadResult = mockMvc.perform(multipart("/api/question-paper/upload")
                        .file(pdfFile)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].id").isNumber())
                .andReturn();

        JsonNode uploadJson = objectMapper.readTree(uploadResult.getResponse().getContentAsString());
        long paperId = uploadJson.get("questionPaperId").asLong();
        long questionId = uploadJson.get("questions").get(0).get("id").asLong();

        MvcResult listPapersResult = mockMvc.perform(get("/api/question-paper")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();
        assertFalse(listPapersResult.getResponse().getContentAsString().contains("password"));

        // 5. User B cannot access User A's paper or generate answer using User A's questionId -> HTTP 403
        mockMvc.perform(get("/api/question-paper/" + paperId + "/questions")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/answers/generate")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "questionId": %d,
                                  "question": "Define primary key.",
                                  "marks": 2,
                                  "aiProvider": "groq"
                                }
                                """.formatted(questionId)))
                .andExpect(status().isForbidden());

        // 6. User A generates answer for paper question, then deletes paper -> succeeds & preserves saved answer
        MvcResult paperAnswerResult = mockMvc.perform(post("/api/answers/generate")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "questionId": %d,
                                  "question": "Define primary key.",
                                  "marks": 2,
                                  "aiProvider": "groq"
                                }
                                """.formatted(questionId)))
                .andExpect(status().isOk())
                .andReturn();
        long paperAnswerId = objectMapper.readTree(paperAnswerResult.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(delete("/api/question-paper/" + paperId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/answers/" + paperAnswerId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.question").value("Define primary key."));

        mockMvc.perform(delete("/api/answers/" + manualAnswerId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/answers/" + manualAnswerId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNotFound());
    }

    @Test
    void providerQuota429AndOptionalSafeFallback() throws Exception {
        String token = registerAndLogin("quota." + System.nanoTime() + "@example.com", "Quota Tester");

        when(geminiService.generateAnswer(anyString(), anyString()))
                .thenThrow(new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Gemini quota exceeded."));
        when(groqService.generateAnswer(anyString(), anyString()))
                .thenReturn("## Fallback Answer\nGenerated via Groq.");

        // Without fallback, returns 429 and never fabricates an answer
        mockMvc.perform(post("/api/answers/generate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "question": "Explain virtual memory.",
                                  "marks": 5,
                                  "aiProvider": "gemini",
                                  "allowFallback": false
                                }
                                """))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value("Gemini quota exceeded."));

        // With allowFallback=true, safely falls back to Groq and reports provider='groq'
        mockMvc.perform(post("/api/answers/generate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "question": "Explain virtual memory.",
                                  "marks": 5,
                                  "aiProvider": "gemini",
                                  "allowFallback": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("groq"))
                .andExpect(jsonPath("$.fallbackUsed").value(true));
    }

    private String registerAndLogin(String email, String name) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","email":"%s","password":"password123"}
                                """.formatted(name, email)))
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
