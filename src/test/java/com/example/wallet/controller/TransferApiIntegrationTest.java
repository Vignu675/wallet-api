package com.example.wallet.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class TransferApiIntegrationTest {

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
    void transfer_succeeds_and_moves_money_correctly() throws Exception {
        UUID alice = api.createFundedAccount("Alice", 10_000);
        UUID bob = api.createFundedAccount("Bob", 2_500);

        var result = api.transfer(alice, bob, 4_000)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fromAccountId").value(alice.toString()))
                .andExpect(jsonPath("$.toAccountId").value(bob.toString()))
                .andExpect(jsonPath("$.amountPaise").value(4_000))
                .andExpect(jsonPath("$.status").value("COMPLETED"));
        UUID transferId = UUID.fromString(api.read(result).get("id").asText());

        assertThat(api.balance(alice)).isEqualTo(6_000);
        assertThat(api.balance(bob)).isEqualTo(6_500);
        // money is conserved
        assertThat(api.balance(alice) + api.balance(bob)).isEqualTo(12_500);

        // both sides are in the ledger, tagged with the transfer, with the right balance after
        assertThat(jdbc.queryForObject("""
                select balance_after_paise from ledger_entries
                where account_id = ? and transfer_id = ? and type = 'TRANSFER_DEBIT'
                """, Long.class, alice, transferId)).isEqualTo(6_000);
        assertThat(jdbc.queryForObject("""
                select balance_after_paise from ledger_entries
                where account_id = ? and transfer_id = ? and type = 'TRANSFER_CREDIT'
                """, Long.class, bob, transferId)).isEqualTo(6_500);

        // and it can be fetched back
        mvc.perform(get("/api/v1/transfers/" + transferId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(transferId.toString()));
    }

    @Test
    void transfer_is_refused_when_balance_would_go_below_zero() throws Exception {
        UUID alice = api.createFundedAccount("Alice", 1_000);
        UUID bob = api.createFundedAccount("Bob", 500);
        int ledgerBefore = ledgerCount(alice, bob);
        int transfersBefore = transferCount(alice, bob);

        api.transfer(alice, bob, 1_001)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"))
                .andExpect(jsonPath("$.status").value(422));

        // NO state changed: balances, ledger and transfers are exactly as before
        assertThat(api.balance(alice)).isEqualTo(1_000);
        assertThat(api.balance(bob)).isEqualTo(500);
        assertThat(ledgerCount(alice, bob)).isEqualTo(ledgerBefore);
        assertThat(transferCount(alice, bob)).isEqualTo(transfersBefore);
    }

    @Test
    void transfer_of_the_exact_balance_is_allowed_and_leaves_zero() throws Exception {
        UUID alice = api.createFundedAccount("Alice", 700);
        UUID bob = api.createAccount("Bob");

        api.transfer(alice, bob, 700).andExpect(status().isCreated());

        assertThat(api.balance(alice)).isZero();
        assertThat(api.balance(bob)).isEqualTo(700);
    }

    @Test
    void transfer_to_the_same_account_is_refused() throws Exception {
        UUID alice = api.createFundedAccount("Alice", 1_000);

        api.transfer(alice, alice, 10)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("SAME_ACCOUNT_TRANSFER"));
        assertThat(api.balance(alice)).isEqualTo(1_000);
    }

    @Test
    void transfer_with_unknown_account_returns_404_and_changes_nothing() throws Exception {
        UUID alice = api.createFundedAccount("Alice", 1_000);

        api.transfer(alice, UUID.randomUUID(), 10)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
        assertThat(api.balance(alice)).isEqualTo(1_000);
    }

    @Test
    void transfer_with_zero_or_negative_amount_is_a_400_validation_error() throws Exception {
        UUID alice = api.createFundedAccount("Alice", 1_000);
        UUID bob = api.createAccount("Bob");

        api.transfer(alice, bob, 0)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0]").value(containsString("amountPaise")));
        api.transfer(alice, bob, -5).andExpect(status().isBadRequest());
    }

    @Test
    void transfer_above_the_maximum_amount_is_refused_with_422() throws Exception {
        UUID alice = api.createFundedAccount("Alice", 1_000);
        UUID bob = api.createAccount("Bob");

        api.transfer(alice, bob, 1_000_000_000_001L)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INVALID_AMOUNT"));
    }

    @Test
    void transfer_with_missing_fields_or_bad_json_is_a_400() throws Exception {
        mvc.perform(post("/api/v1/transfers").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mvc.perform(post("/api/v1/transfers").contentType(MediaType.APPLICATION_JSON).content("{nope"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void unknown_transfer_returns_404() throws Exception {
        mvc.perform(get("/api/v1/transfers/" + UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TRANSFER_NOT_FOUND"));
    }

    private int ledgerCount(UUID a, UUID b) {
        return jdbc.queryForObject("select count(*) from ledger_entries where account_id in (?, ?)",
                Integer.class, a, b);
    }

    private int transferCount(UUID a, UUID b) {
        return jdbc.queryForObject("""
                select count(*) from transfers where from_account_id in (?, ?) or to_account_id in (?, ?)
                """, Integer.class, a, b, a, b);
    }
}
