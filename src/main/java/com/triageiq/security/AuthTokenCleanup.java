package com.triageiq.security;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AuthTokenCleanup {
    private final JdbcTemplate jdbcTemplate;

    public AuthTokenCleanup(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Scheduled(cron = "${triageiq.auth.token-cleanup-cron:0 20 3 * * *}")
    @Transactional
    public void cleanup() {
        jdbcTemplate.update("""
                DELETE FROM email_action_tokens
                WHERE consumed_at < now() - interval '7 days'
                   OR expires_at < now() - interval '30 days'
                """);
        jdbcTemplate.update("""
                DELETE FROM company_signup_requests
                WHERE created_at < now() - interval '30 days'
                """);
    }
}
