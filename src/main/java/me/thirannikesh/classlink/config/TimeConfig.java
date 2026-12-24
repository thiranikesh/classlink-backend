package me.thirannikesh.classlink.config;

import java.time.Clock;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
public class TimeConfig {

	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}

	/** Tests turn the jobs off and call the services themselves. */
	@Configuration
	@EnableScheduling
	@ConditionalOnProperty(name = "classlink.jobs.enabled", havingValue = "true")
	static class Scheduling {
	}
}
