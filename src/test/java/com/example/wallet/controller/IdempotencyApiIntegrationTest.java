package com.example.wallet.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
class IdempotencyApiIntegrationTest {

    private static final int RACING_REQUESTS = 12;

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;

    private ApiTestSupport api;

    @BeforeEach
    void setUp() {
        api = new ApiTestSupport(mvc, json);
    }

    @Test
    void same_key_and_same_payload_transfer_has_the_effect_of_one() throws Exception {
        UUID alice = api.createFundedAccount("Alice", 10_000);
        UUID bob = api.createAccount("Bob");
        String key = newKey();

        MockHttpServletResponse first = api.transfer(key, alice, bob, 3_000)
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Idempotent-Replayed"))
                .andReturn().getResponse();
        MockHttpServletResponse retry = api.transfer(key, alice, bob, 3_000)
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andReturn().getResponse();

        assertThat(retry.getContentAsString()).isEqualTo(first.getContentAsString());   // same body
        assertThat(retry.getHeader("Location")).isEqualTo(first.getHeader("Location"));
        assertThat(api.balance(alice)).isEqualTo(7_000);                                // moved once, not twice
        assertThat(api.balance(bob)).isEqualTo(3_000);
        assertThat(transferRows(alice)).isEqualTo(1);
        assertThat(ledgerRows(alice)).isEqualTo(2);                                     // deposit + one debit
    }

    @Test
    void same_key_and_same_payload_deposit_has_the_effect_of_one() throws Exception {
        UUID account = api.createAccount("Asha");
        String key = newKey();

        String first = api.deposit(key, account, 500).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String retry = api.deposit(key, account, 500).andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andReturn().getResponse().getContentAsString();

        assertThat(retry).isEqualTo(first);
        assertThat(api.balance(account)).isEqualTo(500);
    }

    @Test
    void same_key_with_a_different_payload_is_rejected_and_has_no_second_effect() throws Exception {
        UUID alice = api.createFundedAccount("Alice", 10_000);
        UUID bob = api.createAccount("Bob");
        String key = newKey();
        api.transfer(key, alice, bob, 1_000).andExpect(status().isCreated());

        api.transfer(key, alice, bob, 2_000)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));

        assertThat(api.balance(alice)).isEqualTo(9_000);
        assertThat(api.balance(bob)).isEqualTo(1_000);
    }

    @Test
    void the_same_key_may_be_used_for_different_operations() throws Exception {
        UUID alice = api.createFundedAccount("Alice", 1_000);
        UUID bob = api.createAccount("Bob");
        String key = newKey();

        api.deposit(key, bob, 50).andExpect(status().isCreated());
        api.transfer(key, alice, bob, 100).andExpect(status().isCreated());   // different scope: not a conflict

        assertThat(api.balance(bob)).isEqualTo(150);
    }

    @Test
    void deposits_and_transfers_require_the_idempotency_key_header() throws Exception {
        UUID alice = api.createFundedAccount("Alice", 1_000);
        UUID bob = api.createAccount("Bob");

        mvc.perform(api.depositRequest(null, alice, 10))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REQUIRED"));
        mvc.perform(api.transferRequest(null, alice, bob, 10))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REQUIRED"));

        assertThat(api.balance(alice)).isEqualTo(1_000);
    }

    @Test
    void malformed_idempotency_keys_are_rejected() throws Exception {
        UUID alice = api.createAccount("Alice");

        api.deposit("x".repeat(256), alice, 10)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_INVALID"));
        api.deposit("has space", alice, 10).andExpect(status().isBadRequest());
        api.deposit("", alice, 10).andExpect(status().isBadRequest());
        assertThat(api.balance(alice)).isZero();
    }

    @Test
    void create_account_is_idempotent_when_a_key_is_given_and_optional_when_not() throws Exception {
        String key = newKey();
        String body = "{\"ownerName\":\"Asha\"}";

        String first = mvc.perform(createAccountRequest(key, body)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String retry = mvc.perform(createAccountRequest(key, body)).andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andReturn().getResponse().getContentAsString();
        assertThat(retry).isEqualTo(first);

        mvc.perform(createAccountRequest(key, "{\"ownerName\":\"Someone Else\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));

        // without a key it still works (and creates a distinct account each time)
        mvc.perform(createAccountRequest(null, body)).andExpect(status().isCreated());
    }

    @Test
    void a_refused_transfer_is_not_stored_so_the_same_key_can_succeed_after_funding() throws Exception {
        UUID alice = api.createFundedAccount("Alice", 100);
        UUID bob = api.createAccount("Bob");
        String key = newKey();

        api.transfer(key, alice, bob, 500).andExpect(status().isUnprocessableEntity());
        api.deposit(newKey(), alice, 900).andExpect(status().isCreated());
        api.transfer(key, alice, bob, 500).andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Idempotent-Replayed"));

        assertThat(api.balance(bob)).isEqualTo(500);
    }

    @Test
    void concurrent_requests_with_the_same_key_have_the_effect_of_one_transfer() throws Exception {
        UUID alice = api.createFundedAccount("Alice", 10_000);
        UUID bob = api.createAccount("Bob");
        String key = newKey();

        List<MockHttpServletResponse> responses = raceIdentically(() -> api.transfer(key, alice, bob, 1_000));

        assertThat(responses).hasSize(RACING_REQUESTS).allSatisfy(r -> assertThat(r.getStatus()).isEqualTo(201));
        assertThat(responses.stream().map(IdempotencyApiIntegrationTest::bodyOf).distinct()).hasSize(1);
        assertThat(responses.stream().filter(r -> r.getHeader("Idempotent-Replayed") == null)).hasSize(1);
        assertThat(api.balance(alice)).isEqualTo(9_000);
        assertThat(api.balance(bob)).isEqualTo(1_000);
        assertThat(transferRows(alice)).isEqualTo(1);
        assertThat(ledgerRows(bob)).isEqualTo(1);
    }

    @Test
    void concurrent_requests_with_the_same_key_have_the_effect_of_one_deposit() throws Exception {
        UUID account = api.createAccount("Asha");
        String key = newKey();

        List<MockHttpServletResponse> responses = raceIdentically(() -> api.deposit(key, account, 700));

        assertThat(responses).allSatisfy(r -> assertThat(r.getStatus()).isEqualTo(201));
        assertThat(api.balance(account)).isEqualTo(700);
        assertThat(ledgerRows(account)).isEqualTo(1);
    }

    @Test
    void concurrent_create_account_requests_with_the_same_key_create_one_account() throws Exception {
        String key = newKey();
        String owner = "Racer-" + key;

        List<MockHttpServletResponse> responses = raceIdentically(() -> mvc.perform(
                createAccountRequest(key, "{\"ownerName\":\"" + owner + "\"}")));

        assertThat(responses).allSatisfy(r -> assertThat(r.getStatus()).isEqualTo(201));
        assertThat(responses.stream().map(IdempotencyApiIntegrationTest::bodyOf).distinct()).hasSize(1);
        assertThat(jdbc.queryForObject("select count(*) from accounts where owner_name = ?", Integer.class, owner))
                .isEqualTo(1);
    }

    /** Fires {@link #RACING_REQUESTS} identical requests at the same instant and returns all responses. */
    private List<MockHttpServletResponse> raceIdentically(RequestAction request) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(RACING_REQUESTS);
        CountDownLatch ready = new CountDownLatch(RACING_REQUESTS);
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<MockHttpServletResponse>> futures = new ArrayList<>();
            for (int i = 0; i < RACING_REQUESTS; i++) {
                Callable<MockHttpServletResponse> task = () -> {
                    ready.countDown();
                    go.await();
                    return request.send().andReturn().getResponse();
                };
                futures.add(pool.submit(task));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            List<MockHttpServletResponse> responses = new ArrayList<>();
            for (Future<MockHttpServletResponse> future : futures) {
                responses.add(future.get(30, TimeUnit.SECONDS));   // a hang here would mean a deadlock
            }
            return responses;
        } finally {
            pool.shutdownNow();
        }
    }

    @FunctionalInterface
    private interface RequestAction {
        org.springframework.test.web.servlet.ResultActions send() throws Exception;
    }

    private MockHttpServletRequestBuilder createAccountRequest(String key, String body) {
        MockHttpServletRequestBuilder request = post("/api/v1/accounts")
                .contentType(MediaType.APPLICATION_JSON).content(body);
        return key == null ? request : request.header("Idempotency-Key", key);
    }

    private static String bodyOf(MockHttpServletResponse response) {
        try {
            return response.getContentAsString();
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String newKey() {
        return UUID.randomUUID().toString();
    }

    private int transferRows(UUID fromAccount) {
        return jdbc.queryForObject("select count(*) from transfers where from_account_id = ?", Integer.class, fromAccount);
    }

    private int ledgerRows(UUID account) {
        return jdbc.queryForObject("select count(*) from ledger_entries where account_id = ?", Integer.class, account);
    }
}
