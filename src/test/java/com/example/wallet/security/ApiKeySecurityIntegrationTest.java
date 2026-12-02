package com.example.wallet.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.wallet.TestMockMvcConfig;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** Uses a MockMvc WITHOUT the default test key, so each request decides for itself what to send. */
@SpringBootTest
@ExtendWith(OutputCaptureExtension.class)
class ApiKeySecurityIntegrationTest {

    private static final String WRONG_KEY = "this-is-a-wrong-key-12345";

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private RequestIdFilter requestIdFilter;
    @Autowired
    private ApiKeyAuthFilter apiKeyAuthFilter;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(requestIdFilter, apiKeyAuthFilter).build();
    }

    @Test
    void request_without_api_key_is_401_problem_detail() throws Exception {
        mvc.perform(get("/api/v1/accounts/" + UUID.randomUUID()))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "ApiKey"))
                .andExpect(header().string("Content-Type", MediaType.APPLICATION_PROBLEM_JSON_VALUE))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.requestId").isNotEmpty());
    }

    @Test
    void request_with_wrong_api_key_is_401_and_the_key_is_never_logged(CapturedOutput output) throws Exception {
        mvc.perform(post("/api/v1/accounts").header("X-API-Key", WRONG_KEY)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ownerName\":\"X\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        assertThat(output.getAll()).contains("Rejected POST /api/v1/accounts").doesNotContain(WRONG_KEY);
    }

    @Test
    void valid_api_key_is_accepted_and_never_logged(CapturedOutput output) throws Exception {
        mvc.perform(post("/api/v1/accounts").header("X-API-Key", TestMockMvcConfig.KEY_ALPHA)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ownerName\":\"Asha\"}"))
                .andExpect(status().isCreated());

        assertThat(output.getAll()).doesNotContain(TestMockMvcConfig.KEY_ALPHA);
    }

    @Test
    void every_api_endpoint_is_protected() throws Exception {
        UUID id = UUID.randomUUID();
        mvc.perform(get("/api/v1/accounts/" + id)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/accounts/" + id + "/balance")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/accounts/" + id + "/transactions")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/accounts/" + id + "/deposits")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/accounts/" + id + "/withdrawals")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/transfers")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/transfers/" + id)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/anything-else")).andExpect(status().isUnauthorized());
    }

    @Test
    void health_swagger_and_openapi_document_are_public() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/transfers']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/accounts/{id}/withdrawals']").exists())
                .andExpect(jsonPath("$.components.securitySchemes.ApiKeyAuth.name").value("X-API-Key"));
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    @Test
    void actuator_does_not_expose_anything_beyond_health() throws Exception {
        mvc.perform(get("/actuator/env")).andExpect(status().isNotFound());
        mvc.perform(get("/actuator/beans")).andExpect(status().isNotFound());
    }

    @Test
    void response_carries_a_request_id_and_echoes_a_safe_caller_supplied_one() throws Exception {
        String generated = mvc.perform(get("/actuator/health")).andReturn().getResponse().getHeader("X-Request-Id");
        assertThat(generated).isNotBlank();

        mvc.perform(get("/actuator/health").header("X-Request-Id", "trace-abc.123"))
                .andExpect(header().string("X-Request-Id", "trace-abc.123"));
    }

    @Test
    void unsafe_request_ids_are_replaced_to_prevent_log_injection() throws Exception {
        String forged = "evil\nFAKE LOG LINE";
        String returned = mvc.perform(get("/actuator/health").header("X-Request-Id", forged))
                .andReturn().getResponse().getHeader("X-Request-Id");

        assertThat(returned).isNotEqualTo(forged).matches("[0-9a-f-]{36}");
    }

    @Test
    void the_same_idempotency_key_used_by_two_different_clients_is_two_independent_requests() throws Exception {
        UUID account = UUID.fromString(mvc.perform(post("/api/v1/accounts")
                        .header("X-API-Key", TestMockMvcConfig.KEY_ALPHA)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ownerName\":\"Shared\"}"))
                .andReturn().getResponse().getContentAsString().replaceAll(".*\"id\":\"([^\"]+)\".*", "$1"));
        String sharedKey = UUID.randomUUID().toString();

        for (String apiKey : new String[] {TestMockMvcConfig.KEY_ALPHA, TestMockMvcConfig.KEY_BETA}) {
            mvc.perform(post("/api/v1/accounts/" + account + "/deposits").header("X-API-Key", apiKey)
                            .header("Idempotency-Key", sharedKey)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"amountPaise\":100}"))
                    .andExpect(status().isCreated())
                    .andExpect(header().doesNotExist("Idempotent-Replayed"));   // not a replay of the other client's call
        }

        mvc.perform(get("/api/v1/accounts/" + account + "/balance").header("X-API-Key", TestMockMvcConfig.KEY_ALPHA))
                .andExpect(jsonPath("$.balancePaise").value(200));
    }
}
