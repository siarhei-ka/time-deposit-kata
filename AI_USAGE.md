# AI usage

## Claude Code

Claude Opus 5.5 (`claude-opus-5-5`) worked as a single agent in Claude Code. The configuration also defines
a separate reviewer for completed changes. The setup in the repository:

- `CLAUDE.md` gives the build commands and the working agreements: frozen calculator results, exactly two
  endpoints, atomic commits made by the developer, and where assumptions and AI usage are recorded.
- `.claude/rules/` adds path-scoped rules for the calculator and for tests, such as literal expected values.
- `.claude/agents/code-reviewer.md` is a read-only reviewer subagent. It checks the calculation against the
  original starter, the hexagonal boundaries, partial or lost balance updates, and test coverage.
- `.claude/skills/submission-check/` is a slash command that audits the repository against every requirement
  in the brief before submission.
- `.claude/settings.json` allows the Maven test command and asks before every commit and push.

- **Analysis, project setup and plan:** analysed the starter, probed the calculator's edge cases, added the
  Claude Code files and wrote the implementation plan.
- **Dependency update:** created this file, updated JUnit, AssertJ, Surefire and the compiler plugin to their
  latest stable versions, and ran the tests before and after.
- **Usage log upkeep:** recorded the work and token counts in this file.
- **Interest policies (plan step 3):** moved the plan rules into `InterestPolicy` implementations, added
  extension tests and compared the results with the original calculator.
- **Dependabot:** added weekly update checks for Maven and Docker Compose.
- **CI workflow:** added a GitHub Actions workflow that builds and tests the project, and Dependabot checks
  for the actions it uses.
- **Use cases (plan step 6):** added the ports and the retrieval and update use cases, connected the
  persistence adapter to them, and tested concurrent and failed updates on PostgreSQL.
- **REST API and Swagger (plan step 7):** added the two endpoints with OpenAPI documentation and Swagger UI,
  and end-to-end tests on PostgreSQL.
- **Domain model refactoring (plan step 8):** made `TimeDeposit` an immutable record, moved it and the
  calculator into the domain package, and compared the results with the original calculator again.
- **Shared PostgreSQL test container:** moved the integration tests to one PostgreSQL container that uses
  the image from `compose.yaml`.
- **Security updates for vulnerable dependencies:** raised Tomcat, Hibernate, the PostgreSQL JDBC driver,
  Commons Codec and Mockito to versions with the reported CVEs fixed, ahead of Spring Boot, and replaced the
  unmaintained `android-json` test dependency with `org.json`.
- **Random seeding for the dev profile:** added `MockSeedingService`, which inserts 5 random time deposits
  at startup and every minute, only when the `dev` profile is active.
- **Documentation and final check (plan step 9):** described running the application and calling the
  endpoints through Swagger, completed the assumptions, ran the reviewer subagent and the submission check,
  and added the calculator tests the reviewer found missing: half-cent rounding and `basic` and `premium`
  deposits older than a year.

Token counts come from the Claude Code session log, as of 2026-12-09 11:37 UTC.

| Scope | Requests | Input tokens | Cached input tokens (included in input) | Output tokens | Total tokens |
|-------|---------:|-------------:|----------------------------------------:|--------------:|-------------:|
| Analysis, project setup and plan | 18 | 1,877,839 | 1,805,096 | 19,621 | 1,897,460 |
| Dependency update | 6 | 792,433 | 771,999 | 3,864 | 796,297 |
| Usage log upkeep | 7 | 1,038,451 | 1,029,765 | 5,683 | 1,044,134 |
| Interest policies (plan step 3) | 6 | 980,097 | 964,584 | 8,261 | 988,358 |
| Dependabot | 5 | 875,881 | 867,772 | 3,507 | 879,388 |
| CI workflow | 5 | 909,036 | 903,576 | 3,506 | 912,542 |
| Use cases (plan step 6) | 12 | 2,622,985 | 2,583,688 | 20,133 | 2,643,118 |
| REST API and Swagger (plan step 7) | 8 | 2,099,394 | 1,874,024 | 14,132 | 2,113,526 |
| Domain model refactoring (plan step 8) | 12 | 3,463,596 | 3,429,241 | 18,162 | 3,481,758 |
| Shared PostgreSQL test container | 7 | 2,210,314 | 2,199,116 | 6,175 | 2,216,489 |
| Security updates for vulnerable dependencies | 11 | 3,891,249 | 3,870,981 | 9,013 | 3,900,262 |
| Random seeding for the dev profile | 22 | 3,357,889 | 3,248,926 | 13,641 | 3,371,530 |
| Documentation and final check (plan step 9) | 19 | 2,987,810 | 2,956,752 | 14,180 | 3,001,990 |
| **Claude Opus 5.5 total** | **138** | **27,106,974** | **26,505,520** | **139,878** | **27,246,852** |

Cached input is mostly the same conversation context, read again on each model request.
The reviewer subagent's step 9 review used about 101,000 tokens of its own, which the table does not include.

## Codex review

OpenAI GPT-6.1 Sol (`gpt-6.1-sol`) ran the initial repository review in Codex as a single agent.
The figures in the Codex sections use normalized usage units. The review was completed on 2026-12-09
in Europe/Warsaw.

| Scope | Input units | Cached input units (included in input) | Output units | Total units |
|-------|------------:|--------------------------------------:|-------------:|------------:|
| Final response request | 17,897 | 13,504 | 474 | 18,372 |
| Full review turn | 117,795 | 96,320 | 2,033 | 119,829 |

The final response request used 374 units for visible text and 100 for reasoning.

## Codex preparation and implementation

OpenAI GPT-6.2 Sol (`gpt-6.2-sol`) worked as a single Codex agent to update the plan and prepare the
implementation baseline. It reviewed the storage behaviour, documented assumptions, added the
calculator regression tests and ran them with Maven. For step 4, it added the Spring Boot skeleton,
the Maven Wrapper and PostgreSQL in Docker Compose, then verified the build and both startup paths.
For step 5, it added the Flyway schema, demo data and JPA persistence, and ran the full verification
suite against PostgreSQL started by Testcontainers. Claude Code worked on the application ports and
use cases in parallel.
For step 8, Codex added ArchUnit rules for domain and application dependencies, ran the unit suite,
and checked that the rules reject deliberate adapter, Spring MVC and JPA dependencies.

Usage for the documented project work in normalized units.

| Scope | Input units | Cached input units (included in input) | Output units | Total units |
|-------|------------:|--------------------------------------:|-------------:|------------:|
| Plan update | 173,336 | 151,616 | 1,067 | 174,404 |
| Before implementation | 474,253 | 463,360 | 3,985 | 478,238 |
| Application skeleton (plan step 4) | 1,214,356 | 1,198,208 | 3,914 | 1,218,270 |
| Persistence through verification (plan step 5) | 1,068,675 | 1,052,800 | 6,371 | 1,075,046 |
| Architecture checks through verification (plan step 8) | 828,383 | 737,088 | 2,077 | 830,460 |
| **GPT-6.2 Sol total** | **3,759,004** | **3,603,072** | **17,415** | **3,776,419** |

The final responses for the plan update, preparation and application skeleton used 96, 209 and 96
output units, respectively. The total for the documented Codex work through step 8 was 3,896,248
units, including the initial review by GPT-6.1 Sol.

## Cost

The session logs provide token counts. The subscription cost and any per-task charges were
unavailable when this entry was written.
