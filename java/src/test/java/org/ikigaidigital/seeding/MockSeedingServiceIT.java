package org.ikigaidigital.seeding;

import org.ikigaidigital.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

// The scheduled runs are pushed past the end of the test, so only explicit calls insert rows.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties = {"seeding.initial-delay=PT1H", "seeding.interval=PT1H"})
@ActiveProfiles("dev")
class MockSeedingServiceIT extends PostgresIntegrationTest {
    @Autowired
    private MockSeedingService seeding;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private Clock clock;

    @Test
    void addsFiveValidDepositsWithNewIdsPerBatch() {
        int maxIdBefore = jdbc.queryForObject("SELECT coalesce(max(id), 0) FROM \"timeDeposits\"", Integer.class);

        seeding.seedBatch();
        seeding.seedBatch();

        var rows = jdbc.queryForList("""
            SELECT id, "planType", "openedDate", "lastInterestAppliedDate", balance
            FROM "timeDeposits" WHERE id > ? ORDER BY id
            """, maxIdBefore);
        var today = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);

        assertThat(rows).extracting(row -> row.get("id"))
            .containsExactly(maxIdBefore + 1, maxIdBefore + 2, maxIdBefore + 3, maxIdBefore + 4, maxIdBefore + 5,
                maxIdBefore + 6, maxIdBefore + 7, maxIdBefore + 8, maxIdBefore + 9, maxIdBefore + 10);
        assertThat(rows).allSatisfy(row -> {
            assertThat(row.get("planType")).isIn("basic", "student", "premium");
            assertThat(((java.sql.Date) row.get("openedDate")).toLocalDate())
                .isBetween(today.minusDays(400), today);
            assertThat(row.get("lastInterestAppliedDate")).isNull();
            assertThat((BigDecimal) row.get("balance"))
                .isBetween(new BigDecimal("100.00"), new BigDecimal("100000.00"))
                .satisfies(balance -> assertThat(balance.scale()).isEqualTo(2));
        });
    }
}
