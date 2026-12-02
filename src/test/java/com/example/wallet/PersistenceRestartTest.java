package com.example.wallet;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.wallet.dto.AccountResponse;
import com.example.wallet.service.AccountService;
import com.example.wallet.service.TransferService;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Proves data survives a restart: boots the real application against a file-based H2 database,
 * writes money, shuts the whole Spring context down, boots a brand-new context on the same file,
 * and checks everything is still there and Flyway did not re-run migrations.
 */
class PersistenceRestartTest {

    @TempDir
    Path dbDir;

    @Test
    void accounts_balances_and_ledger_survive_an_application_restart() {
        UUID alice;
        UUID bob;
        UUID transferId;
        int migrationsAfterFirstStart;

        try (ConfigurableApplicationContext first = start()) {
            AccountService accounts = first.getBean(AccountService.class);
            alice = accounts.createAccount("Alice").id();
            bob = accounts.createAccount("Bob").id();
            accounts.deposit(alice, 10_000);
            transferId = first.getBean(TransferService.class).transfer(alice, bob, 3_500).id();
            migrationsAfterFirstStart = appliedMigrations(first.getBean(JdbcTemplate.class));
        }   // context closed: the "application" is now stopped

        try (ConfigurableApplicationContext second = start()) {
            AccountService accounts = second.getBean(AccountService.class);
            AccountResponse restoredAlice = accounts.getAccount(alice);

            assertThat(restoredAlice.ownerName()).isEqualTo("Alice");
            assertThat(restoredAlice.balancePaise()).isEqualTo(6_500);
            assertThat(accounts.getBalance(bob).balancePaise()).isEqualTo(3_500);
            assertThat(second.getBean(TransferService.class).getTransfer(transferId).amountPaise()).isEqualTo(3_500);

            JdbcTemplate jdbc = second.getBean(JdbcTemplate.class);
            assertThat(jdbc.queryForObject("select count(*) from ledger_entries", Integer.class)).isEqualTo(3);
            assertThat(jdbc.queryForObject("select count(*) from accounts", Integer.class)).isEqualTo(2);
            // Migrations ran on the first start and were NOT applied a second time on restart.
            assertThat(migrationsAfterFirstStart).isPositive();
            assertThat(appliedMigrations(jdbc)).isEqualTo(migrationsAfterFirstStart);
        }
    }

    /** Flyway's own marker row has a null version; real migrations have one. */
    private static int appliedMigrations(JdbcTemplate jdbc) {
        return jdbc.queryForObject(
                "select count(*) from flyway_schema_history where version is not null and success = true",
                Integer.class);
    }

    private ConfigurableApplicationContext start() {
        return new SpringApplicationBuilder(WalletApplication.class)
                .web(WebApplicationType.NONE)
                // Command-line args have the highest precedence, beating the test classpath's in-memory URL.
                .run("--spring.datasource.url=jdbc:h2:file:" + dbDir.resolve("wallet")
                        + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH");
    }
}
