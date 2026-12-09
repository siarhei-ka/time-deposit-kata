# Implementation plan

Build a REST API and persistence around the existing calculator without changing its results.
Resolve the issues found in the initial review and pin the calculator's behaviour before starting
the refactor, database and API work.

## Stack

Java 25, Spring Boot 4.2.0, PostgreSQL, Flyway, JPA, springdoc 3.2.1 (Swagger UI),
Testcontainers 2.0.5, ArchUnit.

## Design decisions

| Topic | Decision |
|-------|----------|
| Retrieve deposits | `GET /time-deposits` |
| Update balances | `POST /time-deposits/balance-updates?asOfDate=2024-02-15`, returns `204`. It is a POST because every call adds interest, including repeat calls for the same date. |
| As-of date | Optional. Resolve the default with an injected `Clock`. See [assumptions](../ASSUMPTIONS.md). |
| Starter classes | `TimeDeposit` is an immutable record in the domain package. `TimeDepositCalculator.updateBalance` returns the updated deposits instead of changing them in place, with the same results as the original calculator. |
| Money | Keep the original `double` arithmetic and store balances as unconstrained PostgreSQL `NUMERIC`. See [assumptions](../ASSUMPTIONS.md). |
| Read side | A separate `record` model that includes `withdrawals`. |
| Concurrent updates | One transaction with `SELECT … FOR UPDATE`, so concurrent calls run one after another. |
| Database names | `timeDeposits`, `openedDate` and so on, exactly as in the README, as quoted identifiers. |

## Package structure

```text
org.ikigaidigital
├── TimeDepositApplication
├── domain                                TimeDeposit, TimeDepositCalculator
│   └── interest                          InterestPolicy and the three plans
├── application                           ports and the two use cases
├── adapter/in/web                        controller, DTOs
├── adapter/out/persistence               JPA
└── config                                bean wiring, Clock
```

## Steps

Every step leaves the build green. Keep commits atomic.

### Before implementation

- [x] **1. Resolve the preparation gaps.** Update the README for the Java-only layout and JDK 25.
  Record product assumptions and the balance storage decision in `ASSUMPTIONS.md`. Document the
  agent workflow, available token counts and cost information in `AI_USAGE.md`.
- [x] **2. Calculation tests.** Assert literal values for the age boundaries 30/31, 45/46 and 365/366,
  the `18.00` and `17.89` `basic` cases, an unknown plan, repeated calls on the same date and the
  interest date. Cover the date stamp when positive interest rounds to `0.00`. Run these tests
  against the original calculator before refactoring it.

### Implementation

- [x] **3. Interest policies.** Move the plan rules into `InterestPolicy` implementations, so that a new
  plan is a new class. The tests from step 2 pass without edits.
- [x] **4. Application skeleton.** Add Spring Boot, the Maven Wrapper and a `compose.yaml` with PostgreSQL.
- [x] **5. Persistence.** Add the migration for both tables, the JPA adapter, and seed data kept separate
  from the schema migration. Use Testcontainers to verify database round trips, including the
  `17.89` repeat-run case.
- [x] **6. Use cases.** Implement retrieval and update behind ports. Test two concurrent updates.
- [x] **7. REST and Swagger.** Add the two endpoints. Test them end to end, with and without a date, and
  check that the OpenAPI document has exactly two operations.
- [x] **8. Architecture test.** Use ArchUnit to check that the domain and the use cases do not depend on
  adapters, Spring MVC or JPA. Move `TimeDeposit` and the calculator into the domain package and make
  `TimeDeposit` a record.
- [x] **9. Documentation and final check.** Describe in the README how to run the application and call the
  endpoints through Swagger. Complete `ASSUMPTIONS.md` and `AI_USAGE.md`. Run the `code-reviewer` agent
  and `/submission-check`.
