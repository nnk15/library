package com.library.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables background maintenance tasks (e.g. purging expired rate_limits rows)
 * exclusively in web application mode so short-lived CLI commands exit cleanly.
 */
@Configuration
@EnableScheduling
@ConditionalOnWebApplication
public class SchedulingConfig {
}
