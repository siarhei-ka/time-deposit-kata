package org.ikigaidigital.seeding;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Adds random time deposits for local development: one batch when the application starts and another every
 * {@code seeding.interval}. Runs only with the {@code dev} profile.
 */
@Service
@Profile("dev")
public class MockSeedingService {
    private static final Logger log = LoggerFactory.getLogger(MockSeedingService.class);
    private static final List<String> PLAN_TYPES = List.of("basic", "student", "premium");
    private static final int MAX_AGE_IN_DAYS = 400;

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final RandomGenerator random = RandomGenerator.getDefault();
    private final int batchSize;

    public MockSeedingService(JdbcTemplate jdbc, Clock clock, @Value("${seeding.batch-size:5}") int batchSize) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.batchSize = batchSize;
    }

    @Scheduled(initialDelayString = "${seeding.initial-delay:PT0S}", fixedRateString = "${seeding.interval:PT1M}")
    @Transactional
    public void seedBatch() {
        // Blocks concurrent inserts, so the next IDs stay free until this transaction commits.
        jdbc.execute("LOCK TABLE \"timeDeposits\" IN SHARE ROW EXCLUSIVE MODE");
        int nextId = jdbc.queryForObject("SELECT coalesce(max(id), 0) + 1 FROM \"timeDeposits\"", Integer.class);
        LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);

        for (int id = nextId; id < nextId + batchSize; id++) {
            jdbc.update("""
                    INSERT INTO "timeDeposits" (id, "planType", "openedDate", "lastInterestAppliedDate", balance)
                    VALUES (?, ?, ?, NULL, ?)
                    """,
                id,
                PLAN_TYPES.get(random.nextInt(PLAN_TYPES.size())),
                today.minusDays(random.nextInt(MAX_AGE_IN_DAYS + 1)),
                BigDecimal.valueOf(random.nextLong(100_00, 100_000_00 + 1), 2));
        }
        log.info("Seeded {} random time deposits with IDs {} to {}", batchSize, nextId, nextId + batchSize - 1);
    }
}
