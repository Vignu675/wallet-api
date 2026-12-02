package com.example.wallet.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Small helpers so the integration tests read like the API walkthrough in the README. */
class ApiTestSupport {

    private final MockMvc mvc;
    private final ObjectMapper json;

    ApiTestSupport(MockMvc mvc, ObjectMapper json) {
        this.mvc = mvc;
        this.json = json;
    }

    UUID createAccount(String owner) throws Exception {
        String body = mvc.perform(post("/api/v1/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ownerName\":\"" + owner + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(json.readTree(body).get("id").asText());
    }

    UUID createFundedAccount(String owner, long paise) throws Exception {
        UUID id = createAccount(owner);
        deposit(id, paise).andExpect(status().isCreated());
        return id;
    }

    /** Deposit with a fresh, unique Idempotency-Key (the common case in tests). */
    ResultActions deposit(UUID accountId, long paise) throws Exception {
        return deposit(UUID.randomUUID().toString(), accountId, paise);
    }

    ResultActions deposit(String idempotencyKey, UUID accountId, long paise) throws Exception {
        return mvc.perform(depositRequest(idempotencyKey, accountId, paise));
    }

    MockHttpServletRequestBuilder depositRequest(String idempotencyKey, UUID accountId, long paise) {
        MockHttpServletRequestBuilder request = post("/api/v1/accounts/" + accountId + "/deposits")
                .contentType(MediaType.APPLICATION_JSON).content("{\"amountPaise\":" + paise + "}");
        return idempotencyKey == null ? request : request.header("Idempotency-Key", idempotencyKey);
    }

    ResultActions withdraw(UUID accountId, long paise) throws Exception {
        return withdraw(UUID.randomUUID().toString(), accountId, paise);
    }

    ResultActions withdraw(String idempotencyKey, UUID accountId, long paise) throws Exception {
        return mvc.perform(withdrawalRequest(idempotencyKey, accountId, paise));
    }

    MockHttpServletRequestBuilder withdrawalRequest(String idempotencyKey, UUID accountId, long paise) {
        MockHttpServletRequestBuilder request = post("/api/v1/accounts/" + accountId + "/withdrawals")
                .contentType(MediaType.APPLICATION_JSON).content("{\"amountPaise\":" + paise + "}");
        return idempotencyKey == null ? request : request.header("Idempotency-Key", idempotencyKey);
    }

    /** Transfer with a fresh, unique Idempotency-Key (the common case in tests). */
    ResultActions transfer(UUID from, UUID to, long paise) throws Exception {
        return transfer(UUID.randomUUID().toString(), from, to, paise);
    }

    ResultActions transfer(String idempotencyKey, UUID from, UUID to, long paise) throws Exception {
        return mvc.perform(transferRequest(idempotencyKey, from, to, paise));
    }

    MockHttpServletRequestBuilder transferRequest(String idempotencyKey, UUID from, UUID to, long paise) {
        MockHttpServletRequestBuilder request = post("/api/v1/transfers").contentType(MediaType.APPLICATION_JSON)
                .content("{\"fromAccountId\":\"" + from + "\",\"toAccountId\":\"" + to
                        + "\",\"amountPaise\":" + paise + "}");
        return idempotencyKey == null ? request : request.header("Idempotency-Key", idempotencyKey);
    }

    long balance(UUID accountId) throws Exception {
        String body = mvc.perform(get("/api/v1/accounts/" + accountId + "/balance"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("balancePaise").asLong();
    }

    JsonNode read(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
