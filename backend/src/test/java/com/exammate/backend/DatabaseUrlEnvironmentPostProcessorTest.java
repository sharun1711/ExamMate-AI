package com.exammate.backend;

import com.exammate.backend.config.DatabaseUrlEnvironmentPostProcessor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseUrlEnvironmentPostProcessorTest {

    private final DatabaseUrlEnvironmentPostProcessor processor = new DatabaseUrlEnvironmentPostProcessor();

    @Test
    void convertsRenderPostgresqlUrlWithCredentials() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("DATABASE_URL", "postgresql://exammate_user:s3cr3t@dpg-123.oregon-postgres.render.com:5432/exammate");

        processor.postProcessEnvironment(env, new SpringApplication(BackendApplication.class));

        assertEquals(
                "jdbc:postgresql://dpg-123.oregon-postgres.render.com:5432/exammate",
                env.getProperty("spring.datasource.url")
        );
        assertEquals("exammate_user", env.getProperty("spring.datasource.username"));
        assertEquals("s3cr3t", env.getProperty("spring.datasource.password"));
    }

    @Test
    void leavesJdbcUrlUntouched() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("DATABASE_URL", "jdbc:postgresql://localhost:5432/exammate");

        processor.postProcessEnvironment(env, new SpringApplication(BackendApplication.class));

        assertNull(env.getProperty("spring.datasource.url"));
    }
}
