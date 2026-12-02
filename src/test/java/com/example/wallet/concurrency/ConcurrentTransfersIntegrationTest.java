package com.example.wallet.concurrency;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.wallet.exception.InsufficientFundsException;
import com.example.wallet.service.AccountService;
import com.example.wallet.service.TransferService;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Hammers the real service layer and database from many threads at once, then proves that no money
 * was created or destroyed, nothing went negative and nothing deadlocked.
 */
@SpringBootTest
class ConcurrentTransfersIntegrationTest {

    private static final int THREADS = 16;
    private static final int ACCOUNTS = 8;
    private static final long OPENING_BALANCE = 100_000;
    private static final int RANDOM_TRANSFERS = 800;
    private static final int OPPOSITE_TRANSFERS_PER_DIRECTION = 300;
    private static final long DEADLOCK_TIMEOUT_SECONDS = 60;

    @Autowired
    private AccountService accounts;
    @Autowired
    private TransferService transfers;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void hundreds_of_random_concurrent_transfers_neither_create_nor_destroy_money() throws Exception {
        List<UUID> ids = fundedAccounts(ACCOUNTS);
        long totalBefore = LedgerInvariants.totalBalance(jdbc);
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger refused = new AtomicInteger();
        Random random = new Random(42);

        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < RANDOM_TRANSFERS; i++) {
            UUID from = ids.get(random.nextInt(ids.size()));
            UUID to = ids.get(random.nextInt(ids.size()));
            if (from.equals(to)) {
                to = ids.get((ids.indexOf(from) + 1) % ids.size());
            }
            long amount = 1 + random.nextInt(60_000);   // large enough that many are refused
            tasks.add(transferTask(from, to, amount, succeeded, refused));
        }

        runConcurrently(tasks);

        assertThat(succeeded.get() + refused.get()).isEqualTo(RANDOM_TRANSFERS);
        assertThat(succeeded.get()).as("some transfers succeeded").isPositive();
        assertThat(refused.get()).as("some transfers were refused for insufficient funds").isPositive();
        assertThat(LedgerInvariants.totalBalance(jdbc)).as("total money before == after").isEqualTo(totalBefore);
        LedgerInvariants.assertAllHold(jdbc);
    }

    @Test
    void opposite_direction_transfers_between_the_same_pair_do_not_deadlock() throws Exception {
        UUID a = fundedAccounts(1).get(0);
        UUID b = fundedAccounts(1).get(0);
        long totalBefore = OPENING_BALANCE * 2;
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger refused = new AtomicInteger();

        // Interleaved A->B and B->A: the classic recipe for a lock-order deadlock if locks are taken "from then to".
        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < OPPOSITE_TRANSFERS_PER_DIRECTION; i++) {
            tasks.add(transferTask(a, b, 10, succeeded, refused));
            tasks.add(transferTask(b, a, 10, succeeded, refused));
        }

        runConcurrently(tasks);

        // Both sides always have plenty of funds, so every single transfer must have succeeded.
        assertThat(succeeded.get()).isEqualTo(OPPOSITE_TRANSFERS_PER_DIRECTION * 2);
        assertThat(refused.get()).isZero();
        long balanceA = accounts.getBalance(a).balancePaise();
        long balanceB = accounts.getBalance(b).balancePaise();
        assertThat(balanceA).isEqualTo(OPENING_BALANCE);   // equal numbers each way cancel out exactly
        assertThat(balanceB).isEqualTo(OPENING_BALANCE);
        assertThat(balanceA + balanceB).isEqualTo(totalBefore);
        LedgerInvariants.assertAllHold(jdbc);
    }

    @Test
    void mixed_concurrent_deposits_withdrawals_and_transfers_keep_money_exactly_accounted_for() throws Exception {
        List<UUID> ids = fundedAccounts(ACCOUNTS);
        long totalBefore = LedgerInvariants.totalBalance(jdbc);
        AtomicLong deposited = new AtomicLong();
        AtomicLong withdrawn = new AtomicLong();
        Random random = new Random(7);

        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < RANDOM_TRANSFERS; i++) {
            UUID account = ids.get(random.nextInt(ids.size()));
            long amount = 1 + random.nextInt(40_000);
            switch (random.nextInt(3)) {
                case 0 -> tasks.add(() -> {
                    accounts.deposit(account, amount);
                    deposited.addAndGet(amount);
                    return null;
                });
                case 1 -> tasks.add(() -> {
                    try {
                        accounts.withdraw(account, amount);
                        withdrawn.addAndGet(amount);
                    } catch (InsufficientFundsException expectedRefusal) {
                        // refused withdrawals must change nothing; the invariants below prove it
                    }
                    return null;
                });
                default -> {
                    UUID other = ids.get((ids.indexOf(account) + 1 + random.nextInt(ids.size() - 1)) % ids.size());
                    tasks.add(transferTask(account, other, amount, new AtomicInteger(), new AtomicInteger()));
                }
            }
        }

        runConcurrently(tasks);

        assertThat(deposited.get()).isPositive();
        assertThat(withdrawn.get()).isPositive();
        assertThat(LedgerInvariants.totalBalance(jdbc))
                .as("total after == total before + successful deposits - successful withdrawals")
                .isEqualTo(totalBefore + deposited.get() - withdrawn.get());
        LedgerInvariants.assertAllHold(jdbc);
    }

    private Callable<Void> transferTask(UUID from, UUID to, long amount, AtomicInteger succeeded, AtomicInteger refused) {
        return () -> {
            try {
                transfers.transfer(from, to, amount);
                succeeded.incrementAndGet();
            } catch (InsufficientFundsException expectedRefusal) {
                refused.incrementAndGet();
            }
            return null;
        };
    }

    private List<UUID> fundedAccounts(int count) {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            UUID id = accounts.createAccount("concurrent-" + i).id();
            accounts.deposit(id, OPENING_BALANCE);
            ids.add(id);
        }
        return ids;
    }

    /**
     * Starts every task at the same instant on a thread pool and waits for all of them.
     * Any exception other than an expected refusal, or a hang, fails the test.
     */
    private void runConcurrently(List<Callable<Void>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch startGate = new CountDownLatch(1);
        try {
            List<Future<Void>> futures = new ArrayList<>();
            for (Callable<Void> task : tasks) {
                futures.add(pool.submit(() -> {
                    startGate.await();
                    return task.call();
                }));
            }
            startGate.countDown();
            for (Future<Void> future : futures) {
                try {
                    future.get(DEADLOCK_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                } catch (TimeoutException hang) {
                    throw new AssertionError("A transfer did not finish in " + DEADLOCK_TIMEOUT_SECONDS
                            + "s: probable deadlock", hang);
                }
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
