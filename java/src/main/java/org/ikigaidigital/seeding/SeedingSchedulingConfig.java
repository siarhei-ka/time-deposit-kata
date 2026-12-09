package org.ikigaidigital.seeding;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables scheduling only for the {@code dev} profile, where {@link MockSeedingService} runs. */
@Configuration
@Profile("dev")
@EnableScheduling
class SeedingSchedulingConfig {
}
