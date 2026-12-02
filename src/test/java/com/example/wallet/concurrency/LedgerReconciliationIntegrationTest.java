package com.example.wallet.concurrency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.wallet.exception.InsufficientFundsException;
import com.example.wallet.service.AccountService;
import com.example.wallet.service.TransferService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Sequential counterpart of the stress test: the invariants hold after ordinary, refused and repeated operations. */
@SpringBootTest
class LedgerReconciliationIntegrationTest {

    @Autowired
    private AccountService accounts;
    @Autowired
    private TransferService transfers;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void ledger_always_reconciles_with_balances_and_money_is_conserved() {
        UUID a = accounts.createAccount("A").id();
        UUID b = accounts.createAccount("B").id();
        accounts.deposit(a, 1_000);
        accounts.deposit(b, 250);
        transfers.transfer(a, b, 400);
        transfers.transfer(b, a, 50);
        assertThatThrownBy(() -> transfers.transfer(a, b, 10_000)).isInstanceOf(InsufficientFundsException.class);

        LedgerInvariants.assertAllHold(jdbc);
        assertThat(accounts.getBalance(a).balancePaise() + accounts.getBalance(b).balancePaise()).isEqualTo(1_250);
    }
}
