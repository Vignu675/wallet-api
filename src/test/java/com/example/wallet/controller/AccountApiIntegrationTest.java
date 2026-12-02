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
class AccountApiIntegrationTest {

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
    void create_account_returns_201_with_location_and_zero_balance() throws Exception {
        mvc.perform(post("/api/v1/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ownerName\":\"Asha\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.ownerName").value("Asha"))
                .andExpect(jsonPath("$.balancePaise").value(0))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                // internals must not leak through the API
                .andExpect(jsonPath("$.version").doesNotExist());
    }

    @Test
    void create_account_with_blank_name_is_a_400() throws Exception {
        mvc.perform(post("/api/v1/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ownerName\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void get_account_and_balance_return_200() throws Exception {
        UUID id = api.createFundedAccount("Asha", 1_234);

        mvc.perform(get("/api/v1/accounts/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.balancePaise").value(1_234));
        mvc.perform(get("/api/v1/accounts/" + id + "/balance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountId").value(id.toString()))
                .andExpect(jsonPath("$.balancePaise").value(1_234));
    }

    @Test
    void unknown_account_is_a_404_problem_detail() throws Exception {
        mvc.perform(get("/api/v1/accounts/" + UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"))
                .andExpect(jsonPath("$.title").value("Not Found"));
    }

    @Test
    void malformed_account_id_is_a_400() throws Exception {
        mvc.perform(get("/api/v1/accounts/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void deposit_returns_201_with_ledger_entry_and_updates_balance() throws Exception {
        UUID id = api.createAccount("Asha");

        api.deposit(id, 5_000)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("DEPOSIT"))
                .andExpect(jsonPath("$.amountPaise").value(5_000))
                .andExpect(jsonPath("$.balanceAfterPaise").value(5_000));
        api.deposit(id, 250).andExpect(jsonPath("$.balanceAfterPaise").value(5_250));

        assertThat(api.balance(id)).isEqualTo(5_250);
    }

    @Test
    void deposit_with_invalid_amount_is_refused_and_balance_is_unchanged() throws Exception {
        UUID id = api.createFundedAccount("Asha", 100);

        api.deposit(id, 0).andExpect(status().isBadRequest());
        api.deposit(id, -1).andExpect(status().isBadRequest());
        api.deposit(id, 1_000_000_000_001L).andExpect(status().isUnprocessableEntity());

        assertThat(api.balance(id)).isEqualTo(100);
    }

    @Test
    void deposit_to_unknown_account_is_a_404() throws Exception {
        api.deposit(UUID.randomUUID(), 100)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
    }

    @Test
    void unknown_route_returns_problem_detail_with_code() throws Exception {
        mvc.perform(get("/api/v1/nope"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
