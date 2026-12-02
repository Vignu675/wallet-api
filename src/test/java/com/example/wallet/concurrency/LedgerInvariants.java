package com.example.wallet.concurrency;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The bookkeeping rules that must hold at ALL times, checked straight against the database
 * (not through the API) so a bug in the service layer cannot hide from them. They are global:
 * they cover every account and entry that exists, whichever test created it.
 */
public final class LedgerInvariants {

    private static final String SIGNED_LEDGER_SUM = """
            coalesce(sum(case
                when l.type in ('DEPOSIT', 'TRANSFER_CREDIT') then l.amount_paise
                when l.type in ('WITHDRAWAL', 'TRANSFER_DEBIT') then -l.amount_paise
            end), 0)""";

    private LedgerInvariants() {
    }

    public static void assertAllHold(JdbcTemplate jdbc) {
        assertNoNegativeBalances(jdbc);
        assertMoneyIsConserved(jdbc);
        assertLedgerReconcilesWithBalances(jdbc);
        assertEveryTransferHasMatchingDebitAndCredit(jdbc);
    }

    public static long totalBalance(JdbcTemplate jdbc) {
        return jdbc.queryForObject("select coalesce(sum(balance_paise), 0) from accounts", Long.class);
    }

    /** Nothing is ever below zero, neither a balance nor a recorded balance-after. */
    static void assertNoNegativeBalances(JdbcTemplate jdbc) {
        assertThat(jdbc.queryForObject("select count(*) from accounts where balance_paise < 0", Integer.class))
                .as("accounts with a negative balance").isZero();
        assertThat(jdbc.queryForObject("select count(*) from ledger_entries where balance_after_paise < 0", Integer.class))
                .as("ledger entries recording a negative balance").isZero();
    }

    /** Transfers only move money, so total balances == everything ever deposited - everything withdrawn. */
    static void assertMoneyIsConserved(JdbcTemplate jdbc) {
        long deposits = jdbc.queryForObject(
                "select coalesce(sum(amount_paise), 0) from ledger_entries where type = 'DEPOSIT'", Long.class);
        long withdrawals = jdbc.queryForObject(
                "select coalesce(sum(amount_paise), 0) from ledger_entries where type = 'WITHDRAWAL'", Long.class);
        assertThat(totalBalance(jdbc)).as("sum of balances == deposits - withdrawals")
                .isEqualTo(deposits - withdrawals);
    }

    /** For every account, replaying its ledger from zero must give exactly its stored balance. */
    static void assertLedgerReconcilesWithBalances(JdbcTemplate jdbc) {
        List<Map<String, Object>> mismatches = jdbc.queryForList("""
                select a.id, a.balance_paise, %s as ledger_sum
                from accounts a left join ledger_entries l on l.account_id = a.id
                group by a.id, a.balance_paise
                having a.balance_paise <> %s
                """.formatted(SIGNED_LEDGER_SUM, SIGNED_LEDGER_SUM));
        assertThat(mismatches).as("accounts whose ledger does not add up to their balance").isEmpty();
    }

    /** Each transfer produced exactly one debit and one credit, both for the transferred amount. */
    static void assertEveryTransferHasMatchingDebitAndCredit(JdbcTemplate jdbc) {
        List<Map<String, Object>> broken = jdbc.queryForList("""
                select t.id from transfers t
                where (select count(*) from ledger_entries l where l.transfer_id = t.id
                         and l.type = 'TRANSFER_DEBIT' and l.account_id = t.from_account_id
                         and l.amount_paise = t.amount_paise) <> 1
                   or (select count(*) from ledger_entries l where l.transfer_id = t.id
                         and l.type = 'TRANSFER_CREDIT' and l.account_id = t.to_account_id
                         and l.amount_paise = t.amount_paise) <> 1
                """);
        assertThat(broken).as("transfers without exactly one matching debit and credit").isEmpty();
    }
}
