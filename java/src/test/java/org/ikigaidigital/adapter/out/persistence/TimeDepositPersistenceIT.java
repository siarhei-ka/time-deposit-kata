package org.ikigaidigital.adapter.out.persistence;

import org.ikigaidigital.domain.TimeDepositCalculator;
import org.ikigaidigital.PostgresIntegrationTest;
import org.ikigaidigital.application.TimeDepositDetails;
import org.ikigaidigital.application.WithdrawalDetails;
import org.ikigaidigital.application.port.in.GetTimeDepositsUseCase;
import org.ikigaidigital.application.port.in.UpdateBalancesUseCase;
import org.ikigaidigital.application.port.out.UpdateTimeDepositsPort;
import org.ikigaidigital.seeding.MockSeedingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class TimeDepositPersistenceIT extends PostgresIntegrationTest {
    @Autowired
    private GetTimeDepositsUseCase getTimeDeposits;

    @Autowired
    private UpdateBalancesUseCase updateBalances;

    @Autowired
    private UpdateTimeDepositsPort updateTimeDeposits;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void seedDatabase() {
        jdbc.execute("TRUNCATE withdrawals, \"timeDeposits\"");
        new ResourceDatabasePopulator(new ClassPathResource("db/seed/demo.sql")).execute(dataSource);
    }

    @Test
    void readsDepositsWithAndWithoutWithdrawals() {
        var today = jdbc.queryForObject("SELECT CURRENT_DATE", LocalDate.class);

        var deposits = getTimeDeposits.getTimeDeposits();

        assertThat(deposits).extracting(TimeDepositDetails::id).containsExactly(1, 2, 3);
        assertThat(deposits.getFirst()).isEqualTo(new TimeDepositDetails(
                1, "basic", new BigDecimal("17.89"), LocalDate.of(2024, 1, 15), null, List.of()));
        assertThat(deposits.get(1)).isEqualTo(new TimeDepositDetails(
                2, "student", new BigDecimal("1200.00"), today.minusDays(60), today.minusDays(30), List.of(
                new WithdrawalDetails(1, new BigDecimal("30.00"), today.minusDays(40)),
                new WithdrawalDetails(2, new BigDecimal("20.00"), today.minusDays(35)))));
        assertThat(deposits.get(2).withdrawals()).containsExactly(
                new WithdrawalDetails(3, new BigDecimal("100.00"), today.minusDays(50)));
    }

    @Test
    void preservesCalculatorPrecisionAcrossCommittedUpdates() {
        var asOfDate = LocalDate.of(2024, 3, 1);

        for (int run = 1; run <= 12; run++) {
            updateBalances.updateBalances(Optional.of(asOfDate));
        }

        assertThat(storedBalance(1)).isEqualByComparingTo("18.020000000000017");
        assertThat(getTimeDeposits.getTimeDeposits().getFirst()).isEqualTo(new TimeDepositDetails(
                1, "basic", new BigDecimal("18.02"), LocalDate.of(2024, 1, 15), asOfDate, List.of()));
    }

    @Test
    void rejectsWithdrawalsWithoutAMatchingDeposit() {
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO withdrawals (id, "timeDepositId", amount, "date")
                VALUES (4, 999, 10.00, CURRENT_DATE)
                """)).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("withdrawals_timeDepositId_fkey");
    }

    @Test
    void appliesInterestFromBothConcurrentUpdates() throws Exception {
        var asOfDate = LocalDate.of(2024, 3, 1);
        jdbc.update("UPDATE \"timeDeposits\" SET balance = 1200.00 WHERE id = 1");
        var firstHasRead = new CountDownLatch(1);
        var firstMayFinish = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            try {
                var first = executor.submit(() -> updateTimeDeposits.updateAll(deposits -> {
                    firstHasRead.countDown();
                    await(firstMayFinish);
                    return new TimeDepositCalculator().updateBalance(deposits, asOfDate);
                }));
                await(firstHasRead);
                var second = executor.submit(() -> updateBalances.updateBalances(Optional.of(asOfDate)));

                waitUntilAnUpdateIsBlocked();
                firstMayFinish.countDown();
                first.get(10, TimeUnit.SECONDS);
                second.get(10, TimeUnit.SECONDS);
            } finally {
                firstMayFinish.countDown();
            }
        }

        assertThat(storedBalance(1)).isEqualByComparingTo("1202.00");
    }

    @Test
    void storesNothingWhenAnUpdateFails() {
        assertThatThrownBy(() -> updateTimeDeposits.updateAll(deposits -> {
            throw new IllegalStateException("update failed");
        })).hasMessageContaining("update failed");

        assertThat(storedBalance(1)).isEqualByComparingTo("17.89");
    }

    @Test
    void doesNotSeedRandomDepositsOutsideTheDevProfile() {
        assertThat(context.getBeansOfType(MockSeedingService.class)).isEmpty();
    }

    private BigDecimal storedBalance(int id) {
        return jdbc.queryForObject("SELECT balance FROM \"timeDeposits\" WHERE id = ?", BigDecimal.class, id);
    }

    private void waitUntilAnUpdateIsBlocked() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (jdbc.queryForObject("""
                SELECT count(*) FROM pg_stat_activity
                WHERE datname = current_database() AND wait_event_type = 'Lock'
                """, Integer.class) == 0) {
            assertThat(System.nanoTime()).as("the second update should wait for the first").isLessThan(deadline);
            Thread.sleep(20);
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(20, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
