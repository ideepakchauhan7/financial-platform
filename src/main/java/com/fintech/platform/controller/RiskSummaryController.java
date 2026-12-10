package com.fintech.platform.controller;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;

import org.springframework.security.access.prepost
    .PreAuthorize;

import org.springframework.web.bind.annotation.*;

@RestController
@Profile("keycloak")
@RequestMapping("/api/risk")
public class RiskSummaryController {

    private final JdbcTemplate jdbc;

    public RiskSummaryController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record RiskSummary(
        long transferCount
    ) {}

    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('PERM_RISK_READ')")
    public RiskSummary summary() {

        Long count = jdbc.queryForObject(
            "SELECT COUNT(*) FROM transfers",
            Long.class
        );

        return new RiskSummary(count);
    }
}