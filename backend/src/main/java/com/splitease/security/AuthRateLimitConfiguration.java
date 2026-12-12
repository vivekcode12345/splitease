package com.splitease.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class AuthRateLimitConfiguration {

    @Bean
    public AuthAttemptRateLimiter authAttemptRateLimiter() {
        return new AuthAttemptRateLimiter(Clock.systemUTC());
    }
}
