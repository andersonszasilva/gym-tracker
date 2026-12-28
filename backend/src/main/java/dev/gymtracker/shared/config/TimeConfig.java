package dev.gymtracker.shared.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class TimeConfig {

	/** Relógio injetável, para testes determinísticos de datas. */
	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}

}
