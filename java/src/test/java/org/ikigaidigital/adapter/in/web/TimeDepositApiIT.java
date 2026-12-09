package org.ikigaidigital.adapter.in.web;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class TimeDepositApiIT {
    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.parse("2024-03-01T12:00:00Z"), ZoneOffset.UTC);
        }
    }

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void seedDatabase() {
        jdbc.execute("TRUNCATE withdrawals, \"timeDeposits\"");
        jdbc.update("""
            INSERT INTO "timeDeposits" (id, "planType", "openedDate", "lastInterestAppliedDate", balance)
            VALUES (1, 'basic', DATE '2024-01-01', NULL, 1200.00),
                   (2, 'premium', DATE '2024-01-20', NULL, 1200.00)
            """);
        jdbc.update("""
            INSERT INTO withdrawals (id, "timeDepositId", amount, "date")
            VALUES (1, 2, 25.50, DATE '2024-02-10')
            """);
    }

    @Test
    void returnsAllDepositsWithTheirWithdrawals() throws Exception {
        var response = get("/time-deposits");

        assertThat(response.statusCode()).isEqualTo(200);
        JSONAssert.assertEquals("""
            [
              {"id": 1, "planType": "basic", "balance": 1200.00, "openedDate": "2024-01-01",
               "lastInterestAppliedDate": null, "withdrawals": []},
              {"id": 2, "planType": "premium", "balance": 1200.00, "openedDate": "2024-01-20",
               "lastInterestAppliedDate": null,
               "withdrawals": [{"id": 1, "amount": 25.50, "date": "2024-02-10"}]}
            ]
            """, response.body(), JSONCompareMode.STRICT);
    }

    @Test
    void updatesBalancesAsOfTodayWhenNoDateIsGiven() throws Exception {
        assertThat(post("/time-deposits/balance-updates").statusCode()).isEqualTo(204);

        JSONAssert.assertEquals("""
            [
              {"id": 1, "balance": 1201.00, "lastInterestAppliedDate": "2024-03-01"},
              {"id": 2, "balance": 1200.00, "lastInterestAppliedDate": null}
            ]
            """, get("/time-deposits").body(), JSONCompareMode.LENIENT);
    }

    @Test
    void updatesBalancesAsOfTheGivenDate() throws Exception {
        assertThat(post("/time-deposits/balance-updates?asOfDate=2024-03-15").statusCode()).isEqualTo(204);

        JSONAssert.assertEquals("""
            [
              {"id": 1, "balance": 1201.00, "lastInterestAppliedDate": "2024-03-15"},
              {"id": 2, "balance": 1205.00, "lastInterestAppliedDate": "2024-03-15"}
            ]
            """, get("/time-deposits").body(), JSONCompareMode.LENIENT);
    }

    @Test
    void documentsExactlyTheTwoEndpoints() throws Exception {
        var response = get("/v3/api-docs");
        assertThat(response.statusCode()).isEqualTo(200);

        Map<String, Map<String, Object>> paths = JsonPath.read(response.body(), "$.paths");
        List<String> operations = new ArrayList<>();
        paths.forEach((path, methods) -> methods.keySet().forEach(method -> operations.add(method + " " + path)));

        assertThat(operations).containsExactlyInAnyOrder("get /time-deposits", "post /time-deposits/balance-updates");
        assertThat(JsonPath.<String>read(response.body(), "$.info.title")).isEqualTo("Time Deposit API");
    }

    @Test
    void servesTheSwaggerUi() throws Exception {
        var request = HttpRequest.newBuilder(uri("/swagger-ui/index.html")).GET().build();

        assertThat(http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(200);
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return http.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(uri(path)).POST(HttpRequest.BodyPublishers.noBody()).build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}
