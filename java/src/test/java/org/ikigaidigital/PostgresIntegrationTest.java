package org.ikigaidigital;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Base class for integration tests. All of them share one PostgreSQL container, which starts once per test run
 * and stops when the JVM exits. The image is the one {@code compose.yaml} uses, so Dependabot updates both.
 */
public abstract class PostgresIntegrationTest {
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(composePostgresImage());

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static String composePostgresImage() {
        Path compose = Stream.of(Path.of("compose.yaml"), Path.of("../compose.yaml"))
            .filter(Files::isRegularFile)
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("compose.yaml not found next to or above "
                + Path.of("").toAbsolutePath()));
        try {
            Matcher image = Pattern.compile("(?m)^\\s*image:\\s*[\"']?(postgres:[^\\s\"']+)").matcher(Files.readString(compose));
            if (!image.find()) {
                throw new IllegalStateException("No postgres image in " + compose.toAbsolutePath());
            }
            return image.group(1);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
