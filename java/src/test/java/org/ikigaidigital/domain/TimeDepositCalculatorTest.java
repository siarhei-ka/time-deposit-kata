package org.ikigaidigital.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TimeDepositCalculatorTest {
    private static final LocalDate AS_OF_DATE = LocalDate.of(2024, 3, 1);

    private final TimeDepositCalculator calculator = new TimeDepositCalculator();

    @Test
    void basicStartsEarningAfterThirtyDays() {
        var day30 = new TimeDeposit(1, "basic", 1200.00, AS_OF_DATE.minusDays(30));
        var day31 = new TimeDeposit(2, "basic", 1200.00, AS_OF_DATE.minusDays(31));

        var updated = calculator.updateBalance(List.of(day30, day31), AS_OF_DATE);

        assertThat(updated).containsExactly(
            new TimeDeposit(1, "basic", 1200.00, AS_OF_DATE.minusDays(30), null),
            new TimeDeposit(2, "basic", 1201.00, AS_OF_DATE.minusDays(31), AS_OF_DATE));
    }

    @Test
    void studentStartsEarningAfterThirtyDays() {
        var day30 = new TimeDeposit(1, "student", 1200.00, AS_OF_DATE.minusDays(30));
        var day31 = new TimeDeposit(2, "student", 1200.00, AS_OF_DATE.minusDays(31));

        var updated = calculator.updateBalance(List.of(day30, day31), AS_OF_DATE);

        assertThat(updated).containsExactly(
            new TimeDeposit(1, "student", 1200.00, AS_OF_DATE.minusDays(30), null),
            new TimeDeposit(2, "student", 1203.00, AS_OF_DATE.minusDays(31), AS_OF_DATE));
    }

    @Test
    void studentStopsEarningOnDay366() {
        var day365 = new TimeDeposit(1, "student", 1200.00, AS_OF_DATE.minusDays(365));
        var priorInterestDate = AS_OF_DATE.minusDays(1);
        var day366 = new TimeDeposit(2, "student", 1200.00, AS_OF_DATE.minusDays(366), priorInterestDate);

        var updated = calculator.updateBalance(List.of(day365, day366), AS_OF_DATE);

        assertThat(updated).containsExactly(
            new TimeDeposit(1, "student", 1203.00, AS_OF_DATE.minusDays(365), AS_OF_DATE),
            new TimeDeposit(2, "student", 1200.00, AS_OF_DATE.minusDays(366), priorInterestDate));
    }

    @Test
    void premiumStartsEarningAfterFortyFiveDays() {
        var day45 = new TimeDeposit(1, "premium", 1200.00, AS_OF_DATE.minusDays(45));
        var day46 = new TimeDeposit(2, "premium", 1200.00, AS_OF_DATE.minusDays(46));

        var updated = calculator.updateBalance(List.of(day45, day46), AS_OF_DATE);

        assertThat(updated).containsExactly(
            new TimeDeposit(1, "premium", 1200.00, AS_OF_DATE.minusDays(45), null),
            new TimeDeposit(2, "premium", 1205.00, AS_OF_DATE.minusDays(46), AS_OF_DATE));
    }

    @Test
    void unknownPlanEarnsNoInterest() {
        var deposit = new TimeDeposit(1, "unknown", 1200.00, AS_OF_DATE.minusDays(90));

        var updated = calculator.updateBalance(List.of(deposit), AS_OF_DATE);

        assertThat(updated).containsExactly(new TimeDeposit(1, "unknown", 1200.00, AS_OF_DATE.minusDays(90), null));
    }

    @Test
    void roundsBasicInterestOnAnEighteenUnitBalanceToOneCent() {
        var deposit = new TimeDeposit(1, "basic", 18.00, AS_OF_DATE.minusDays(31));

        var updated = calculator.updateBalance(List.of(deposit), AS_OF_DATE);

        assertThat(updated.getFirst().balance()).isEqualTo(18.01);
        assertThat(updated.getFirst().lastInterestAppliedDate()).isEqualTo(AS_OF_DATE);
    }

    @Test
    void compoundsInterestWhenTheSameDateIsUsedAgain() {
        var deposits = List.of(new TimeDeposit(1, "basic", 18.00, AS_OF_DATE.minusDays(31)));

        var updated = calculator.updateBalance(calculator.updateBalance(deposits, AS_OF_DATE), AS_OF_DATE);

        assertThat(updated.getFirst().balance()).isEqualTo(18.03);
        assertThat(updated.getFirst().lastInterestAppliedDate()).isEqualTo(AS_OF_DATE);
    }

    @Test
    void stampsTheDateWhenPositiveInterestRoundsToZero() {
        var priorInterestDate = AS_OF_DATE.minusDays(1);
        var deposit = new TimeDeposit(1, "basic", 1.00, AS_OF_DATE.minusDays(31), priorInterestDate);

        var updated = calculator.updateBalance(List.of(deposit), AS_OF_DATE);

        assertThat(updated.getFirst().balance()).isEqualTo(1.00);
        assertThat(updated.getFirst().lastInterestAppliedDate()).isEqualTo(AS_OF_DATE);
    }

    @Test
    void keepsTheBalancePrecisionThatAffectsTheNextAccrual() {
        var deposits = List.of(new TimeDeposit(1, "basic", 17.89, AS_OF_DATE.minusDays(46)));

        for (int run = 0; run < 11; run++) {
            deposits = calculator.updateBalance(deposits, AS_OF_DATE);
        }
        assertThat(deposits.getFirst().balance()).isEqualTo(18.000000000000018);

        deposits = calculator.updateBalance(deposits, AS_OF_DATE);

        assertThat(deposits.getFirst().balance()).isEqualTo(18.020000000000017);
    }

    @Test
    void roundsInterestHalfWayBetweenCentsUp() {
        var basic = new TimeDeposit(1, "basic", 150.00, AS_OF_DATE.minusDays(31));
        var student = new TimeDeposit(2, "student", 50.00, AS_OF_DATE.minusDays(31));
        var premium = new TimeDeposit(3, "premium", 30.00, AS_OF_DATE.minusDays(46));

        var updated = calculator.updateBalance(List.of(basic, student, premium), AS_OF_DATE);

        assertThat(updated).containsExactly(
            new TimeDeposit(1, "basic", 150.13, AS_OF_DATE.minusDays(31), AS_OF_DATE),
            new TimeDeposit(2, "student", 50.13, AS_OF_DATE.minusDays(31), AS_OF_DATE),
            new TimeDeposit(3, "premium", 30.13, AS_OF_DATE.minusDays(46), AS_OF_DATE));
    }

    @Test
    void basicAndPremiumKeepEarningAfterAYear() {
        var basic = new TimeDeposit(1, "basic", 1200.00, AS_OF_DATE.minusDays(366));
        var premium = new TimeDeposit(2, "premium", 1200.00, AS_OF_DATE.minusDays(366));

        var updated = calculator.updateBalance(List.of(basic, premium), AS_OF_DATE);

        assertThat(updated).containsExactly(
            new TimeDeposit(1, "basic", 1201.00, AS_OF_DATE.minusDays(366), AS_OF_DATE),
            new TimeDeposit(2, "premium", 1205.00, AS_OF_DATE.minusDays(366), AS_OF_DATE));
    }

    @Test
    void leavesTheGivenDepositsUnchanged() {
        var deposit = new TimeDeposit(1, "basic", 1200.00, AS_OF_DATE.minusDays(31));
        var deposits = List.of(deposit);

        calculator.updateBalance(deposits, AS_OF_DATE);

        assertThat(deposits).containsExactly(new TimeDeposit(1, "basic", 1200.00, AS_OF_DATE.minusDays(31), null));
    }
}
