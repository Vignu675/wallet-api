package com.example.wallet.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class WithdrawalAndHistoryApiIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;

    private ApiTestSupport api;

    @BeforeEach
    void setUp() {
        api = new ApiTestSupport(mvc, json);
    }

    @Test
    void withdrawal_reduces_balance_and_records_a_ledger_entry() throws Exception {
        UUID id = api.createFundedAccount("Asha", 1_000);

        api.withdraw(id, 400)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("WITHDRAWAL"))
                .andExpect(jsonPath("$.amountPaise").value(400))
                .andExpect(jsonPath("$.balanceAfterPaise").value(600));

        assertThat(api.balance(id)).isEqualTo(600);
    }

    @Test
    void withdrawal_of_the_exact_balance_is_allowed() throws Exception {
        UUID id = api.createFundedAccount("Asha", 250);

        api.withdraw(id, 250).andExpect(status().isCreated());

        assertThat(api.balance(id)).isZero();
    }

    @Test
    void withdrawal_that_would_go_below_zero_is_refused_and_changes_nothing() throws Exception {
        UUID id = api.createFundedAccount("Asha", 100);

        api.withdraw(id, 101)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"));

        assertThat(api.balance(id)).isEqualTo(100);
        mvc.perform(get("/api/v1/accounts/" + id + "/transactions"))
                .andExpect(jsonPath("$.totalElements").value(1));   // only the original deposit
    }

    @Test
    void withdrawal_requires_an_idempotency_key_and_is_idempotent() throws Exception {
        UUID id = api.createFundedAccount("Asha", 1_000);

        mvc.perform(api.withdrawalRequest(null, id, 100))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REQUIRED"));

        String key = UUID.randomUUID().toString();
        api.withdraw(key, id, 100).andExpect(status().isCreated());
        api.withdraw(key, id, 100).andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"));
        assertThat(api.balance(id)).isEqualTo(900);   // taken out once
    }

    @Test
    void withdrawal_validation_and_unknown_account() throws Exception {
        UUID id = api.createFundedAccount("Asha", 100);

        api.withdraw(id, 0).andExpect(status().isBadRequest());
        api.withdraw(id, 1_000_000_000_001L).andExpect(status().isUnprocessableEntity());
        api.withdraw(UUID.randomUUID(), 10).andExpect(status().isNotFound());
        assertThat(api.balance(id)).isEqualTo(100);
    }

    @Test
    void history_is_paginated_newest_first_and_covers_every_kind_of_entry() throws Exception {
        UUID alice = api.createFundedAccount("Alice", 1_000);   // entry 1: DEPOSIT
        UUID bob = api.createAccount("Bob");
        api.transfer(alice, bob, 300).andExpect(status().isCreated());   // entry 2: TRANSFER_DEBIT
        api.withdraw(alice, 50).andExpect(status().isCreated());         // entry 3: WITHDRAWAL
        Thread.sleep(5);   // keep timestamps distinct so "newest first" is unambiguous
        api.deposit(alice, 20).andExpect(status().isCreated());          // entry 4: DEPOSIT

        mvc.perform(get("/api/v1/accounts/" + alice + "/transactions?page=0&size=2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[0].amountPaise").value(20))      // newest
                .andExpect(jsonPath("$.content[0].balanceAfterPaise").value(670));
        mvc.perform(get("/api/v1/accounts/" + alice + "/transactions?page=1&size=2"))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[1].type").value("DEPOSIT"))      // oldest is last
                .andExpect(jsonPath("$.content[1].amountPaise").value(1_000));
        mvc.perform(get("/api/v1/accounts/" + alice + "/transactions?page=5&size=2"))
                .andExpect(jsonPath("$.content.length()").value(0));

        mvc.perform(get("/api/v1/accounts/" + bob + "/transactions"))
                .andExpect(jsonPath("$.content[0].type").value("TRANSFER_CREDIT"))
                .andExpect(jsonPath("$.content[0].transferId").isNotEmpty());
    }

    @Test
    void history_rejects_bad_paging_parameters_and_unknown_accounts() throws Exception {
        UUID id = api.createAccount("Asha");

        mvc.perform(get("/api/v1/accounts/" + id + "/transactions?size=0"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mvc.perform(get("/api/v1/accounts/" + id + "/transactions?size=101")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/accounts/" + id + "/transactions?page=-1")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/accounts/" + id + "/transactions?page=abc")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/accounts/" + UUID.randomUUID() + "/transactions"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
    }
}
