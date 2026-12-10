
package com.fintech.platform;

import com.nimbusds.jose.jwk.RSAKey;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.boot.test.context.SpringBootTest;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;

import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.interfaces.*;
import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

import static org.springframework.security.test.web.servlet
    .setup.SecurityMockMvcConfigurers.springSecurity;

import static org.springframework.test.web.servlet
    .request.MockMvcRequestBuilders.*;

import static org.springframework.test.web.servlet
    .result.MockMvcResultMatchers.*;

@Testcontainers
@ActiveProfiles({"test", "keycloak"})
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.MOCK
)
class KeycloakAuthorizationTests {

    @Container
    static final PostgreSQLContainer db =
        new PostgreSQLContainer("postgres:17");


    // Isolated test signing keys.
    private static final KeyPair KEYS = generateKeys();

    private static final JwtEncoder SIGNER =
        NimbusJwtEncoder.withKeyPair(
            (RSAPublicKey) KEYS.getPublic(),
            (RSAPrivateKey) KEYS.getPrivate()
        )
        .algorithm(SignatureAlgorithm.RS256)
        .build();

    private static final HttpServer JWKS = startJwks();

    private static final String ISSUER =
        "http://127.0.0.1:"
        + JWKS.getAddress().getPort()
        + "/realms/finance";


    @Autowired
    WebApplicationContext context;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PasswordEncoder passwords;

    private MockMvc mvc;


    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {

        registry.add("spring.datasource.url", db::getJdbcUrl);
        registry.add("spring.datasource.username", db::getUsername);
        registry.add("spring.datasource.password", db::getPassword);
        registry.add("app.jwt.private-key", FinancialPlatformApplicationTests::testJwtPrivateKey);
        registry.add("app.jwt.public-key", FinancialPlatformApplicationTests::testJwtPublicKey);
        registry.add("app.keycloak.issuer", () -> ISSUER);
        registry.add(
                "app.keycloak.jwks-uri",
                () -> ISSUER + "/protocol/openid-connect/certs"
        );
    }


    @BeforeEach
    void setup() {

        mvc = MockMvcBuilders
            .webAppContextSetup(context)
            .apply(springSecurity())
            .build();
    }


    @AfterAll
    static void stopJwks() {

        JWKS.stop(0);
    }


    private static KeyPair generateKeys() {

        try {

            var generator =
                KeyPairGenerator.getInstance("RSA");

            generator.initialize(2048);

            return generator.generateKeyPair();

        } catch (GeneralSecurityException ex) {

            throw new IllegalStateException(ex);
        }
    }


    private static String unsigned(BigInteger value) {

        byte[] bytes = value.toByteArray();

        if (bytes[0] == 0) {
            bytes = Arrays.copyOfRange(
                bytes, 1, bytes.length
            );
        }

        return Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(bytes);
    }


    private static HttpServer startJwks() {

        try {

            var key =
                (RSAPublicKey) KEYS.getPublic();
            String keyId = new RSAKey.Builder(key)
                .keyIDFromThumbprint()
                .build()
                .getKeyID();

            String body = """
                {
                    "keys": [
                        {
                            "kty": "RSA",
                            "alg": "RS256",
                            "kid": "%s",
                            "use": "sig",
                            "n": "%s",
                            "e": "%s"
                        }
                    ]
                }
                """.formatted(
                    keyId,
                    unsigned(key.getModulus()),
                    unsigned(key.getPublicExponent())
                );

            var server = HttpServer.create(
                new InetSocketAddress(
                    "127.0.0.1", 0
                ),
                0
            );

            server.createContext(
                "/realms/finance/protocol/openid-connect/certs",

                exchange -> {

                    byte[] response = body.getBytes(
                        StandardCharsets.UTF_8
                    );

                    exchange.getResponseHeaders().set(
                        "Content-Type",
                        "application/json"
                    );

                    exchange.sendResponseHeaders(
                        200,
                        response.length
                    );

                    try (var output =
                             exchange.getResponseBody()) {

                        output.write(response);
                    }
                }
            );

            server.start();

            return server;

        } catch (Exception ex) {

            throw new IllegalStateException(ex);
        }
    }


    private record Actor(
        String username,
        String subject,
        long accountId
    ) {}


    private Actor customer() {

        String username = UUID.randomUUID().toString();

        String subject = UUID.randomUUID().toString();

        Long customerId = jdbc.queryForObject("""
            INSERT INTO customers
                (name, email, created_at)

            VALUES (?, ?, CURRENT_TIMESTAMP)

            RETURNING id
            """,

            Long.class,
            "Synthetic Customer",
            username + "@example.invalid"
        );

        jdbc.update("""
            INSERT INTO app_users
                (username, password_hash, role, customer_id)

            VALUES (?, ?, 'CUSTOMER', ?)
            """,

            username,
            passwords.encode(
                "Synthetic-Password-69!"
            ),
            customerId
        );

        Long accountId = jdbc.queryForObject("""
            INSERT INTO accounts
                (customer_id, currency, balance,
                 status, created_at)

            VALUES (
                ?, 'INR', 0.00,
                'ACTIVE', CURRENT_TIMESTAMP
            )

            RETURNING id
            """,

            Long.class,
            customerId
        );

        jdbc.update("""
            INSERT INTO external_identities
                (issuer, subject, client_id,
                 kind, local_username)

            VALUES (?, ?, 'finance-cli', 'HUMAN', ?)
            """,

            ISSUER,
            subject,
            username
        );

        return new Actor(
            username, subject, accountId
        );
    }


    private String serviceIdentity() {

        String subject = UUID.randomUUID().toString();

        jdbc.update("""
            INSERT INTO external_identities
                (issuer, subject, client_id, kind)

            VALUES (?, ?, 'risk-service', 'SERVICE')
            """,

            ISSUER,
            subject
        );

        return subject;
    }


    private String token(
            String subject,
            String client,
            String role,
            String audience,
            String type) {

        Instant now = Instant.now();

        var claims = JwtClaimsSet.builder()

            .issuer(ISSUER)
            .subject(subject)
            .audience(List.of(audience))
            .issuedAt(now)
            .expiresAt(now.plusSeconds(300))

            .claim("azp", client)
            .claim("typ", type)

            .claim(
                "realm_access",
                Map.of("roles", List.of(role))
            )

            .build();

        return SIGNER.encode(
            JwtEncoderParameters.from(
                JwsHeader.with(SignatureAlgorithm.RS256)
                    .type("JWT")
                    .build(),
                claims
            )
        ).getTokenValue();
    }


    private String customerBearer(Actor actor) {

        return "Bearer " + token(
            actor.subject(),
            "finance-cli",
            "finance-customer",
            "financial-api",
            "Bearer"
        );
    }


    @Test
    void shouldPreserveAccountOwnership()
            throws Exception {

        Actor first = customer();
        Actor second = customer();

        String authorization =
            customerBearer(first);

        mvc.perform(
            get("/api/accounts/{id}", first.accountId())
        )
        .andExpect(status().isUnauthorized());


        mvc.perform(
            get("/api/accounts/{id}", first.accountId())
                .header("Authorization", authorization)
        )
        .andExpect(status().isOk());


        mvc.perform(
            get("/api/accounts/{id}", second.accountId())
                .header("Authorization", authorization)
        )
        .andExpect(status().isForbidden());


        mvc.perform(
            get("/api/accounts/search")
                .header("Authorization", authorization)
        )
        .andExpect(status().isForbidden());
    }


    @Test
    void shouldRejectWrongAudienceAndTokenType()
            throws Exception {

        Actor actor = customer();

        String wrongAudience = token(
            actor.subject(),
            "finance-cli",
            "finance-customer",
            "another-api",
            "Bearer"
        );

        mvc.perform(
            get("/api/accounts/{id}", actor.accountId())
                .header(
                    "Authorization",
                    "Bearer " + wrongAudience
                )
        )
        .andExpect(status().isUnauthorized());


        String wrongType = token(
            actor.subject(),
            "finance-cli",
            "finance-customer",
            "financial-api",
            "ID"
        );

        mvc.perform(
            get("/api/accounts/{id}", actor.accountId())
                .header(
                    "Authorization",
                    "Bearer " + wrongType
                )
        )
        .andExpect(status().isUnauthorized());
    }


    @Test
    void shouldRejectWrongRoleAndUnknownIdentity()
            throws Exception {

        Actor actor = customer();

        String wrongRole = token(
            actor.subject(),
            "finance-cli",
            "finance-admin",
            "financial-api",
            "Bearer"
        );

        mvc.perform(
            get("/api/accounts/search")
                .header(
                    "Authorization",
                    "Bearer " + wrongRole
                )
        )
        .andExpect(status().isUnauthorized());


        String unlinked = token(
            UUID.randomUUID().toString(),
            "finance-cli",
            "finance-customer",
            "financial-api",
            "Bearer"
        );

        mvc.perform(
            get("/api/accounts/{id}", actor.accountId())
                .header(
                    "Authorization",
                    "Bearer " + unlinked
                )
        )
        .andExpect(status().isUnauthorized());
    }


    @Test
    void shouldRestrictMachineIdentity()
            throws Exception {

        Actor actor = customer();

        String authorization = "Bearer " + token(
            serviceIdentity(),
            "risk-service",
            "risk-reader",
            "financial-api",
            "Bearer"
        );

        mvc.perform(
            get("/api/risk/summary")
                .header("Authorization", authorization)
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.transferCount").isNumber());


        mvc.perform(
            get("/api/accounts/{id}", actor.accountId())
                .header("Authorization", authorization)
        )
        .andExpect(status().isForbidden());


        mvc.perform(
            get("/api/accounts/search")
                .header("Authorization", authorization)
        )
        .andExpect(status().isForbidden());
    }


    @Test
    void shouldRejectDisabledIdentity()
            throws Exception {

        Actor actor = customer();

        String authorization =
            customerBearer(actor);

        jdbc.update("""
            UPDATE external_identities

            SET enabled = FALSE

            WHERE issuer = ?
              AND subject = ?
            """,

            ISSUER,
            actor.subject()
        );

        mvc.perform(
            get("/api/accounts/{id}", actor.accountId())
                .header("Authorization", authorization)
        )
        .andExpect(status().isUnauthorized());
    }


    @Test
    void shouldEnforceCorsPolicy()
            throws Exception {

        mvc.perform(
            options("/api/risk/summary")

                .header(
                    "Origin",
                    "http://127.0.0.1:5173"
                )

                .header(
                    "Access-Control-Request-Method",
                    "GET"
                )

                .header(
                    "Access-Control-Request-Headers",
                    "Authorization"
                )
        )
        .andExpect(status().isOk())

        .andExpect(header().string(
            "Access-Control-Allow-Origin",
            "http://127.0.0.1:5173"
        ));


        mvc.perform(
            options("/api/risk/summary")

                .header(
                    "Origin",
                    "https://untrusted.example.invalid"
                )

                .header(
                    "Access-Control-Request-Method",
                    "GET"
                )
        )
        .andExpect(status().isForbidden());
    }
}
