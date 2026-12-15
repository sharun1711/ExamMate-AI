package com.exammate.backend.config;

import com.exammate.backend.repository.AnswerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;

@Component
public class SchemaCompatibilityRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SchemaCompatibilityRunner.class);

    private final AnswerRepository answerRepository;
    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;

    public SchemaCompatibilityRunner(
            AnswerRepository answerRepository,
            JdbcTemplate jdbcTemplate,
            DataSource dataSource) {
        this.answerRepository = answerRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) {
        int updated = answerRepository.backfillMissingAnswerUsers();
        if (updated > 0) {
            log.info("Backfilled direct user ownership on {} existing answer record(s).", updated);
        }

        try (Connection connection = dataSource.getConnection()) {
            String product = connection.getMetaData().getDatabaseProductName();
            if (product != null && product.toLowerCase().contains("postgresql")) {
                jdbcTemplate.execute("ALTER TABLE users ALTER COLUMN password DROP NOT NULL");
            }
            jdbcTemplate.execute("UPDATE users SET auth_provider = 'LOCAL' WHERE auth_provider IS NULL");
        } catch (Exception ex) {
            log.debug("Schema compatibility step skipped: {}", ex.getMessage());
        }
    }
}
