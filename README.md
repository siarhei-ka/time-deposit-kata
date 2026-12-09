# Time Deposit Refactoring Kata - Take-Home Assignment

## Background

At XA Bank, a junior developer implemented the domain logic for a time deposit (savings)
product. The calculation **works correctly and is running in production**. What is missing is
everything around it: there is no API and no persistence.

Your job is to build that missing layer around the existing calculator.

The existing `TimeDepositCalculator.updateBalance` method is **functioning correctly** in
production; keep its behaviour unchanged.

The original Java calculator is the source of truth for the calculation. The description below
summarises its behaviour.

## Build and test

Install JDK 25 and run the test suite from the repository root. The Maven Wrapper downloads Maven
on first use. On Windows, use `mvnw.cmd` in place of `./mvnw`.

```sh
./mvnw -f java/pom.xml test
```

The calculator tests run without a database. With Docker running, use `./mvnw -f java/pom.xml verify`
to also run the PostgreSQL integration tests with Testcontainers.

## Run locally

Start PostgreSQL from the repository root.

```sh
docker compose up -d --wait postgres
```

Start Spring Boot in another terminal. Flyway applies the schema migrations at startup. The
application listens on port 8080 by default.

```sh
./mvnw -f java/pom.xml spring-boot:run
```

Connect to `127.0.0.1:5432` with database `time_deposits`, username `time_deposit` and password
`time_deposit`. Set the same `POSTGRES_PORT` in both terminals to use a different local port.
The standard `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` and
`SPRING_DATASOURCE_PASSWORD` environment variables override the local connection defaults.

After the application starts, you can load demo deposits and withdrawals. Existing rows with the
same IDs retain their data.

```sh
docker compose exec -T postgres psql --single-transaction --set=ON_ERROR_STOP=1 \
  --username=time_deposit --dbname=time_deposits < java/src/main/resources/db/seed/demo.sql
```

With the `dev` profile, the application also adds 5 random time deposits at startup and 5 more
every minute. The profile is off by default, so nothing is generated elsewhere.

```sh
./mvnw -f java/pom.xml spring-boot:run -Dspring-boot.run.profiles=dev
```

Run `docker compose down` to stop the service and keep the named data volume.

## Call the endpoints through Swagger

With the application running, open <http://localhost:8080/swagger-ui/index.html>. The OpenAPI
contract is at <http://localhost:8080/v3/api-docs>. Load the demo data first, or use the `dev`
profile, so there is something to see.

1. Expand **GET /time-deposits**, select **Try it out**, then **Execute**. The response lists every
   deposit with `id`, `planType`, `balance`, `openedDate`, `lastInterestAppliedDate` and
   `withdrawals`.
2. Expand **POST /time-deposits/balance-updates** and select **Try it out**. Enter an `asOfDate` such
   as `2024-03-01`, or leave it empty to use today in UTC, then select **Execute**. A successful
   update returns `204 No Content`.
3. Run **GET /time-deposits** again to see the new balances. Each update adds another month of
   interest, also when the same date is sent again.

The same calls from the command line:

```sh
curl http://localhost:8080/time-deposits
curl -X POST 'http://localhost:8080/time-deposits/balance-updates?asOfDate=2024-03-01'
curl -X POST http://localhost:8080/time-deposits/balance-updates
```

## Solution overview

The application follows a hexagonal layout under `java/src/main/java/org/ikigaidigital`:

| Package | Contents |
|---------|----------|
| `domain` | `TimeDeposit`, `TimeDepositCalculator` and one `InterestPolicy` per plan type, free of framework code |
| `application` | The two use cases and the ports they use |
| `adapter/in/web` | The REST controller, response models and OpenAPI description |
| `adapter/out/persistence` | JPA entities and the repository that implements the outbound ports |
| `config` | Wiring of the domain and application classes |
| `seeding` | The random data generator for the `dev` profile |

A new plan type is a new `InterestPolicy` implementation; the calculator and the API stay
unchanged. ArchUnit tests keep the domain and application free of adapter and framework
dependencies. [The implementation plan](docs/PLAN.md) records how the solution was built.

## Existing behaviour (what the code does)

`TimeDepositCalculator.updateBalance` takes the list of time deposits and an as-of date. The
starter updated each deposit's balance in place; the solution keeps the same arithmetic but returns
new, immutable deposits in the same order.

All rates are **annual**. The plan rules are:

| Plan type (`planType`) | Annual rate | Earns interest when |
|------------------------|-------------|---------------------|
| `basic` | 1% | age > 30 days |
| `student` | 3% | 30 < age < 366 days |
| `premium` | 5% | age > 45 days |
| anything else | — | never |

- **Age** is the number of whole days between a deposit's `openedDate` and the as-of date.
- Each call adds one month of interest to the balance: `balance × annualRate / 12`.
- The interest is **rounded to 2 decimal places with half-up rounding** — in the Java reference
  `new BigDecimal(interest).setScale(2, RoundingMode.HALF_UP)` — and then added to the balance.
- No plan earns anything while **age ≤ 30 days**.
- When the interest before rounding is positive, the calculator **records the as-of date in
  `lastInterestAppliedDate`**. It never reads that field back.
- **Unknown `planType` values earn nothing.**

The calculator tests pin the tariff boundaries, rounding, date stamps and repeated updates with
literal expected values.

## What you must build

1. **A REST API with exactly two endpoints:**
   - retrieve all time deposits;
   - update the balances of all time deposits. This endpoint accepts an **optional date
     parameter that defaults to today**.
   - OpenAPI/Swagger documentation (and any health endpoint) does **not** count towards the
     "exactly two".
2. **Persistence:** store the time deposits in a database. Seeding that database with your own
   data is your job and is **not** an endpoint.
3. **The retrieval endpoint returns each deposit as** `id`, `planType`, `balance`, `openedDate`,
   `lastInterestAppliedDate`, `withdrawals`.
4. **Tables:**

   `timeDeposits`

   | Column | Type |
   |--------|------|
   | `id` | Integer (primary key) |
   | `planType` | String (required) |
   | `openedDate` | Date (required) |
   | `lastInterestAppliedDate` | Date (nullable) |
   | `balance` | Decimal (required) |

   `withdrawals`

   | Column | Type |
   |--------|------|
   | `id` | Integer (primary key) |
   | `timeDepositId` | Integer (foreign key, required) |
   | `amount` | Decimal (required) |
   | `date` | Date (required) |

## Constraints and limitations

- The existing calculation **results must be preserved** — the same inputs must produce the same
  balances. Prove it with tests that assert **literal expected values**; do not re-implement the
  calculation in the test code.
- Handling invalid input, unknown plan types, or exceptions is **not required**.
- A **single currency** is assumed.
- The design must be **extensible** to accommodate future complexity in interest calculation.
- Some details are deliberately left out of the brief — see the Assumptions section below.

## Code quality

- Adhere to SOLID principles, design patterns and clean-code practices where applicable.
- Use any tools, frameworks or libraries you find suitable.
- Preferred stack:
  - Use an OpenAPI Swagger contract.
  - Embrace Hexagonal Architecture.
  - Follow atomic commit practices.
  - Utilise testcontainers.

## AI-assisted development

Set up and use an AI harness or agent workflow throughout the exercise, and document it in
`AI_USAGE.md`. `AI_USAGE.md` must contain:

- the agent setup — a single agent or multiple agents, and briefly what the setup is / what each
  agent does;
- the model(s) you used;
- the cost — approximate subscription or API spend, tokens if known.

## Assumptions

Record your assumptions in [ASSUMPTIONS.md](ASSUMPTIONS.md). For each open point, explain what was
unclear, what you assumed, and why.
Assumptions belong only in `ASSUMPTIONS.md`.

## Submission

- Provide clear instructions on how to trigger the endpoints using the Swagger contract.
- **Do not** create a pull request or a new branch in the ikigai-digital repository. Fork the
  repository into your own public GitHub repository and develop the solution there.
- Email the link to your public GitHub repository.
- The final solution must include **exactly two API endpoints**.
- Include `ASSUMPTIONS.md` (see above).
- Include `AI_USAGE.md` (see above).
- Include tests that show your work did not change the existing calculator's results. Assert
  literal expected values; do not re-implement the calculation in the test code.
