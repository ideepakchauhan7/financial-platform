
package com.fintech.platform.security;

import org.springframework.context.annotation.Profile;
import org.springframework.core.convert.converter.Converter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import org.springframework.security.authentication
    .AbstractAuthenticationToken;

import org.springframework.security.core.authority
    .SimpleGrantedAuthority;

import org.springframework.security.oauth2.jwt.Jwt;

import org.springframework.security.oauth2.server.resource
    .InvalidBearerTokenException;

import org.springframework.security.oauth2.server.resource
    .authentication.JwtAuthenticationToken;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
@Profile("keycloak")
public class KeycloakPrincipalConverter
        implements Converter<
            Jwt,
            AbstractAuthenticationToken
        > {

    private final JdbcTemplate jdbc;

    public KeycloakPrincipalConverter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private record Binding(
        String clientId,
        String kind,
        String username,
        String role
    ) {}

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {

        String issuer = jwt.getClaimAsString("iss");
        String subject = jwt.getSubject();
        String client = jwt.getClaimAsString("azp");

        // Resolve only explicitly linked identities.
        Binding binding = jdbc.query("""
            SELECT

                e.client_id,

                e.kind,

                e.local_username,

                CASE
                    WHEN e.kind = 'SERVICE'
                        THEN 'RISK_SERVICE'
                    ELSE u.role
                END AS effective_role

            FROM external_identities e

            LEFT JOIN app_users u
                ON u.username = e.local_username

            WHERE e.issuer = ?
              AND e.subject = ?
              AND e.enabled = TRUE

              AND (
                  e.kind = 'SERVICE'

                  OR (
                      e.kind = 'HUMAN'
                      AND u.enabled = TRUE

                      AND (
                          u.locked_until IS NULL
                          OR u.locked_until
                             <= statement_timestamp()
                      )
                  )
              )
            """,

            (rs, row) -> new Binding(
                rs.getString("client_id"),
                rs.getString("kind"),
                rs.getString("local_username"),
                rs.getString("effective_role")
            ),

            issuer,
            subject
        ).stream()
         .findFirst()
         .orElseThrow(this::invalidIdentity);

        // Ensure this token came through the expected client.
        if (!binding.clientId().equals(client)) {

            throw invalidIdentity();
        }

        // Require the corresponding external realm role.
        String expectedRole = switch (binding.role()) {

            case "CUSTOMER" -> "finance-customer";

            case "ADMIN" -> "finance-admin";

            case "RISK_SERVICE" -> "risk-reader";

            default -> throw invalidIdentity();
        };

        Map<String, Object> realm =
            jwt.getClaimAsMap("realm_access");

        if (realm == null
            || !(realm.get("roles") instanceof List<?> roles)
            || !roles.contains(expectedRole)) {

            throw invalidIdentity();
        }

        // Roles alone do not define every allowed operation.
        List<String> permissions = jdbc.queryForList("""
            SELECT permission
            FROM role_permissions
            WHERE role = ?
            """,

            String.class,
            binding.role()
        );

        var authorities =
            new ArrayList<SimpleGrantedAuthority>();

        // Preserve compatibility with Day 66 annotations.
        authorities.add(
            new SimpleGrantedAuthority(
                "ROLE_" + binding.role()
            )
        );

        for (String permission : permissions) {

            authorities.add(
                new SimpleGrantedAuthority(
                    "PERM_" + permission
                )
            );
        }

        String principalName =
            binding.kind().equals("HUMAN")

                ? binding.username()

                : "service:" + binding.clientId();

        return new JwtAuthenticationToken(
            jwt,
            authorities,
            principalName
        );
    }

    private InvalidBearerTokenException invalidIdentity() {

        return new InvalidBearerTokenException(
            "Identity is not authorized for this application"
        );
    }
}
