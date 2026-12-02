package com.example.wallet.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class ApiKeyAuthenticatorTest {

    private final ApiKeyAuthenticator authenticator =
            new ApiKeyAuthenticator(new SecurityProperties(List.of("key-one-aaaaaaaa", " key-two-bbbbbbbb ", " ")));

    @Test
    void accepts_every_configured_key_and_ignores_surrounding_whitespace_and_blank_entries() {
        assertThat(authenticator.authenticate("key-one-aaaaaaaa")).isPresent();
        assertThat(authenticator.authenticate("key-two-bbbbbbbb")).isPresent();
    }

    @Test
    void rejects_wrong_missing_empty_and_near_miss_keys() {
        assertThat(authenticator.authenticate("wrong")).isEmpty();
        assertThat(authenticator.authenticate("key-one-aaaaaaa")).isEmpty();      // one char short
        assertThat(authenticator.authenticate("key-one-aaaaaaaaa")).isEmpty();    // one char long
        assertThat(authenticator.authenticate("")).isEmpty();
        assertThat(authenticator.authenticate(null)).isEmpty();
    }

    @Test
    void different_keys_get_different_stable_client_ids_that_do_not_contain_the_key() {
        String one = authenticator.authenticate("key-one-aaaaaaaa").orElseThrow();
        String two = authenticator.authenticate("key-two-bbbbbbbb").orElseThrow();

        assertThat(one).isNotEqualTo(two).isEqualTo(authenticator.authenticate("key-one-aaaaaaaa").orElseThrow());
        assertThat(one).hasSize(12).doesNotContain("key-one");
    }

    @Test
    void fails_closed_when_no_keys_are_configured() {
        ApiKeyAuthenticator none = new ApiKeyAuthenticator(new SecurityProperties(null));

        assertThat(none.authenticate("anything")).isEmpty();
        assertThat(none.authenticate("")).isEmpty();
    }
}
