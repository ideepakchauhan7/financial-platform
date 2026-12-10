
package com.fintech.platform;

import com.fintech.platform.dto.FinancialDtos.*;
import com.fintech.platform.entity.Customer;
import com.fintech.platform.repository.CustomerRepository;
import com.fintech.platform.service.AccountService;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.fintech.platform.dto.IdentityDtos.*;

import com.fintech.platform.service.IdentityService;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@Testcontainers
@AutoConfigureMockMvc
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
class FinancialPlatformApplicationTests {

    private static final String TEST_PASSWORD = "test-password-long-enough";

    private static final KeyPair TEST_JWT_KEYS = generateTestJwtKeys();

    static String testJwtPrivateKey() {
        return pem("PRIVATE KEY", TEST_JWT_KEYS.getPrivate().getEncoded());
    }

    static String testJwtPublicKey() {
        return pem("PUBLIC KEY", TEST_JWT_KEYS.getPublic().getEncoded());
    }

    private static KeyPair generateTestJwtKeys() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (java.security.GeneralSecurityException ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    private static String pem(String type, byte[] encodedKey) {
        return "-----BEGIN " + type + "-----\n"
                + Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(encodedKey)
                + "\n-----END " + type + "-----";
    }

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @DynamicPropertySource
    static void databaseProperties(
            DynamicPropertyRegistry registry) {

        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("app.jwt.private-key", FinancialPlatformApplicationTests::testJwtPrivateKey);
        registry.add("app.jwt.public-key", FinancialPlatformApplicationTests::testJwtPublicKey);
    }

    @Autowired
    private AccountService service;

    @Autowired
    private CustomerRepository customers;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate transactions;

    @PersistenceContext
    private EntityManager em;

    @Autowired
    private IdentityService identities;

    @Autowired
    private org.springframework.security.crypto.password.PasswordEncoder encoder;

    @Autowired
    private MockMvc mvc;

    private CustomerResponse createCustomer() {

        return service.registerCustomer(
                new CreateCustomerRequest(
                        "Test Customer",
                        UUID.randomUUID() + "@example.com"));
    }

    // TEST 1: Account creation and real persistence
    @Test
    void shouldCreateZeroBalanceAccount() {

        CustomerResponse customer = createCustomer();

        AccountResponse created = service.openAccount(
                new CreateAccountRequest(customer.id()));

        AccountResponse stored = service.getAccount(created.id());

        assertEquals(customer.id(), stored.customerId());

        assertEquals(
                new BigDecimal("0.00"),
                stored.balance());

        assertEquals("INR", stored.currency());
        assertEquals("ACTIVE", stored.status());
    }

    // TEST 2: Duplicate customer email
    @Test
    void shouldRejectDuplicateEmail() {

        CustomerResponse customer = createCustomer();

        assertThrows(
                DataIntegrityViolationException.class,
                () -> service.registerCustomer(
                        new CreateCustomerRequest(
                                "Another Customer",
                                customer.email())));
    }

    // TEST 3: Database rejects an invalid owner
    @Test
    void shouldEnforceForeignKey() {

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("""
                        INSERT INTO accounts
                            (customer_id, currency, balance,
                             status, created_at)
                        VALUES (-1, 'INR', 0.00,
                                'ACTIVE', CURRENT_TIMESTAMP)
                        """));
    }

    // TEST 4: Database rejects invalid money
    @Test
    void shouldRejectNegativeAndNaNBalances() {

        CustomerResponse customer = createCustomer();

        AccountResponse account = service.openAccount(
                new CreateAccountRequest(customer.id()));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("""
                        UPDATE accounts
                        SET balance = -1.00
                        WHERE id = ?
                        """, account.id()));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("""
                        UPDATE accounts
                        SET balance = 'NaN'::numeric
                        WHERE id = ?
                        """, account.id()));

        assertEquals(
                new BigDecimal("0.00"),
                service.getAccount(account.id()).balance());
    }

    // TEST 5: Identity and dirty checking
    @Test
    void shouldTrackManagedEntityChanges() {

        CustomerResponse customer = createCustomer();

        transactions.executeWithoutResult(status -> {

            Customer first = em.find(
                    Customer.class, customer.id());

            Customer second = em.find(
                    Customer.class, customer.id());

            assertSame(first, second);

            first.rename("Updated Customer");

            // No repository.save() call.
            em.flush();

            em.clear();

            Customer reloaded = em.find(
                    Customer.class, customer.id());

            assertNotSame(first, reloaded);

            assertEquals(
                    "Updated Customer",
                    reloaded.getName());
        });

        assertEquals(
                "Updated Customer",
                customers.findById(customer.id())
                        .orElseThrow()
                        .getName());
    }

    // TEST 6: Flush does not prevent rollback
    @Test
    void shouldRollbackEvenAfterFlush() {

        CustomerResponse customer = createCustomer();

        assertThrows(
                IllegalStateException.class,

                () -> transactions.executeWithoutResult(
                        status -> {

                            Customer managed = em.find(
                                    Customer.class, customer.id());

                            managed.rename("Temporary Name");

                            em.flush();

                            throw new IllegalStateException(
                                    "Simulated business failure");
                        }));

        Customer stored = customers.findById(customer.id())
                .orElseThrow();

        assertEquals(
                "Test Customer",
                stored.getName());
    }

    @Test
    void shouldHashPasswordsAndSupportLegacyBcrypt() {

        String password = TEST_PASSWORD;

        String first = encoder.encode(password);

        String second = encoder.encode(password);

        assertTrue(first.startsWith("{argon2id}"));

        assertNotEquals(first, second);

        assertTrue(encoder.matches(password, first));

        assertFalse(
                encoder.matches("wrong-password", first));

        String legacy = "{bcrypt}"
                + new BCryptPasswordEncoder(10)
                        .encode(password);

        assertTrue(
                encoder.matches(password, legacy));
    }

    @Test
    void shouldRegisterCustomerAtomically()
            throws Exception {

        String username = UUID.randomUUID().toString();

        String body = """
                {
                    "name": "Synthetic Customer",
                    "email": "%s@example.invalid",
                    "username": "%s",
                    "password": "%s"
                }
                """.formatted(
                username,
                username,
                TEST_PASSWORD);

        mvc.perform(
                post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value(username));

        String role = jdbc.queryForObject(
                "SELECT role FROM app_users WHERE username = ?",
                String.class,
                username);

        assertEquals("CUSTOMER", role);

        mvc.perform(
                post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict());
    }

}
