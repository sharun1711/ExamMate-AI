package com.exammate.backend;

import com.exammate.backend.dto.ProviderHealthStatus;
import com.exammate.backend.exception.ApiException;
import com.exammate.backend.service.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class AIModelHubIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private Filter springSecurityFilterChain;

    @Autowired
    private AIProviderFactory providerFactory;

    @Autowired
    private AIModelRegistry modelRegistry;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();
    }

    @Test
    void registryListsAllFiveProvidersAndHonestAvailability() throws Exception {
        String token = registerAndLogin("hub." + System.nanoTime() + "@example.com");

        mockMvc.perform(get("/api/ai/models")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.providers.length()").value(5))
                .andExpect(jsonPath("$.models.length()").value(14));

        mockMvc.perform(get("/api/ai/health")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[0].configured").value(false))
                .andExpect(jsonPath("$[0].healthy").value(false));
    }

    @Test
    void providerAliasesAndUnconfiguredClientsFailCleanly() {
        assertSame(providerFactory.getProvider("anthropic"), providerFactory.getProvider("claude"));
        assertSame(providerFactory.getProvider("kimi"), providerFactory.getProvider("moonshot"));
        assertSame(providerFactory.getProvider("hunyuan"), providerFactory.getProvider("tencent"));

        AnthropicService anthropic = new AnthropicService("", "claude-sonnet-5-5");
        KimiService kimi = new KimiService("", "kimi-k3.1-pro");
        HunyuanService hunyuan = new HunyuanService("", "hunyuan-turbos-latest");

        for (AIProvider provider : List.of(anthropic, kimi, hunyuan)) {
            assertFalse(provider.isConfigured());
            ProviderHealthStatus health = provider.checkHealth();
            assertFalse(health.isConfigured());
            assertFalse(health.isHealthy());

            ApiException ex = assertThrows(ApiException.class, () -> provider.generateAnswer("Hello"));
            assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
        }

        assertTrue(modelRegistry.findModel("anthropic", "claude-opus-5-5").isPresent());
        assertTrue(modelRegistry.findModel("kimi", "kimi-k3.1-pro-highspeed").isPresent());
        assertTrue(modelRegistry.findModel("hunyuan", "hunyuan-turbos-latest").isPresent());
    }

    private String registerAndLogin(String email) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hub User\",\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated());

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }
}
