package com.exammate.backend;

import com.exammate.backend.service.GeminiService;
import com.exammate.backend.service.GroqService;
import com.exammate.backend.service.RateLimitService;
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

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:exammate_ratelimit_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "app.rate-limit.enabled=true",
        "app.rate-limit.trusted-proxies=10.0.0.0/8",
        "app.rate-limit.login.max-requests=3",
        "app.rate-limit.login.window-seconds=1",
        "app.rate-limit.register.max-requests=2",
        "app.rate-limit.register.window-seconds=60",
        "app.rate-limit.generate.max-requests=2",
        "app.rate-limit.generate.window-seconds=60",
        "app.rate-limit.upload.max-requests=2",
        "app.rate-limit.upload.window-seconds=60",
        "app.rate-limit.ai-health.max-requests=2",
        "app.rate-limit.ai-health.window-seconds=60"
})
class RateLimitIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private Filter springSecurityFilterChain;

    @Autowired
    private RateLimitService rateLimitService;

    @MockitoBean
    private GeminiService geminiService;

    @MockitoBean
    private GroqService groqService;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        rateLimitService.clear();
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();

        when(geminiService.getProviderName()).thenReturn("gemini");
        when(geminiService.getDisplayName()).thenReturn("Google Gemini");
        when(geminiService.getDefaultModel()).thenReturn("gemini-3.8-flash");
        when(geminiService.isConfigured()).thenReturn(true);
        when(geminiService.generateAnswer(anyString(), anyString()))
                .thenReturn("## Answer\nGenerated content.");

        when(groqService.getProviderName()).thenReturn("groq");
        when(groqService.getDisplayName()).thenReturn("Groq");
        when(groqService.getDefaultModel()).thenReturn("openai/gpt-oss-120b");
        when(groqService.isConfigured()).thenReturn(true);
    }

    @Test
    void loginAndRegisterLimitsRejectExcessWith429AndResetAfterWindow() throws Exception {
        String email = "ratelimit.login." + System.nanoTime() + "@example.com";

        // Register 2 accounts succeeds, 3rd exceeds register limit (2/60s)
        mockMvc.perform(post("/api/auth/register")
                        .with(req -> {
                            req.setRemoteAddr("198.51.100.10");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"User 1\",\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/auth/register")
                        .with(req -> {
                            req.setRemoteAddr("198.51.100.10");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"User 2\",\"email\":\"second." + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated());

        // Spoofed X-Forwarded-For from untrusted remoteAddr must NOT bypass register limit
        mockMvc.perform(post("/api/auth/register")
                        .with(req -> {
                            req.setRemoteAddr("198.51.100.10");
                            return req;
                        })
                        .header("X-Forwarded-For", "203.0.113.99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"User 3\",\"email\":\"third." + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.message").value(containsString("Too many registration attempts")));

        // Login limit is 3 per 1s window
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .with(req -> {
                                req.setRemoteAddr("198.51.100.11");
                                return req;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(post("/api/auth/login")
                        .with(req -> {
                            req.setRemoteAddr("198.51.100.11");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.message").value(containsString("Too many login attempts")));

        // Wait > 1s for login window reset -> succeeds again
        Thread.sleep(1150);

        mockMvc.perform(post("/api/auth/login")
                        .with(req -> {
                            req.setRemoteAddr("198.51.100.11");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void authenticatedEndpointsIsolateDifferentUsersAndEnforceUploadAndHealthLimits() throws Exception {
        String tokenA = registerAndLoginFromIp("usera." + System.nanoTime() + "@example.com", "10.0.0.1", "203.0.113.1");
        String tokenB = registerAndLoginFromIp("userb." + System.nanoTime() + "@example.com", "10.0.0.1", "203.0.113.2");

        // User A uses 2 answer generations -> 3rd gets 429
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/answers/generate")
                            .header("Authorization", "Bearer " + tokenA)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"question\":\"Explain paging.\",\"marks\":5,\"aiProvider\":\"gemini\"}"))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(post("/api/answers/generate")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Explain paging.\",\"marks\":5,\"aiProvider\":\"gemini\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.message").value(containsString("rate limit")));

        // User B from the same remote IP is isolated and succeeds
        mockMvc.perform(post("/api/answers/generate")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Explain paging.\",\"marks\":5,\"aiProvider\":\"gemini\"}"))
                .andExpect(status().isOk());

        // PDF upload limit (2/60s) for User A
        byte[] pdfBytes = createSamplePdf(List.of("PART - A", "1 Define deadlock."));
        for (int i = 0; i < 2; i++) {
            MockMultipartFile pdf = new MockMultipartFile("file", "paper.pdf", "application/pdf", pdfBytes);
            mockMvc.perform(multipart("/api/question-paper/upload")
                            .file(pdf)
                            .header("Authorization", "Bearer " + tokenA))
                    .andExpect(status().isOk());
        }

        MockMultipartFile thirdPdf = new MockMultipartFile("file", "paper.pdf", "application/pdf", pdfBytes);
        mockMvc.perform(multipart("/api/question-paper/upload")
                        .file(thirdPdf)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));

        // AI health check limit (2/60s) for User A, User B still succeeds
        mockMvc.perform(get("/api/ai/health").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/ai/health").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/ai/health").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));

        mockMvc.perform(get("/api/ai/health").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk());
    }

    @Test
    void unauthenticatedRequestsCannotBypassProtection() throws Exception {
        // Unauthenticated requests below limit get 401, exceeding limit get 429 (spoofed header ignored)
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/answers/generate")
                            .with(req -> {
                                req.setRemoteAddr("198.51.100.55");
                                return req;
                            })
                            .header("X-Forwarded-For", "203.0.113." + (10 + i))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"question\":\"Explain OS.\",\"marks\":5}"))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/answers/generate")
                        .with(req -> {
                            req.setRemoteAddr("198.51.100.55");
                            return req;
                        })
                        .header("X-Forwarded-For", "203.0.113.200")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Explain OS.\",\"marks\":5}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(get("/api/ai/health")
                            .with(req -> {
                                req.setRemoteAddr("198.51.100.56");
                                return req;
                            }))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(get("/api/ai/health")
                        .with(req -> {
                            req.setRemoteAddr("198.51.100.56");
                            return req;
                        }))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }

    private String registerAndLoginFromIp(String email, String proxyIp, String clientIp) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .with(req -> {
                            req.setRemoteAddr(proxyIp);
                            return req;
                        })
                        .header("X-Forwarded-For", clientIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"User\",\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated());

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .with(req -> {
                            req.setRemoteAddr(proxyIp);
                            return req;
                        })
                        .header("X-Forwarded-For", clientIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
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
