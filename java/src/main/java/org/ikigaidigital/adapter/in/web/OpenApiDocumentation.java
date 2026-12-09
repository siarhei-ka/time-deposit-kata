package org.ikigaidigital.adapter.in.web;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(info = @Info(
    title = "Time Deposit API",
    version = "1.0",
    description = """
        Retrieves time deposits and applies monthly interest to their balances.

        Interest uses annual rates: `basic` 1% after 30 days, `student` 3% from day 31 to day 365, \
        `premium` 5% after 45 days. Other plan types earn nothing. Each balance update adds one month of \
        interest, rounded half-up to cents."""))
class OpenApiDocumentation {
}
