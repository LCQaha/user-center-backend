package com.lcq.usercenterbackend.service;

import com.lcq.usercenterbackend.mail.RegistrationEmailAddress;
import com.lcq.usercenterbackend.user.mapper.UserAccountMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class EmailClaimIntegrationTest {
    @Autowired UserAccountMapper accounts;
    @Autowired TransactionTemplate transactions;
    @Autowired JdbcTemplate jdbc;

    @Test
    void simultaneousClaimsOnGmailAliasesLeaveExactlyOnePermanentOwner() throws Exception {
        String base = UUID.randomUUID().toString().replace("-", "");
        String address = base + "@gmail.com";
        String alias = base.charAt(0) + "." + base.substring(1) + "+claim@googlemail.com";
        var ready = new CountDownLatch(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(contender(11, address, ready));
            var second = pool.submit(contender(22, alias, ready));
            boolean firstWon = first.get(15, TimeUnit.SECONDS);
            assertNotEquals(firstWon, second.get(15, TimeUnit.SECONDS));
            long winner = firstWon ? 11 : 22;
            assertTrue(accounts.isEmailClaimedByOther(alias, null));
            assertFalse(accounts.isEmailClaimedByOther(address, winner));
            assertEquals(Boolean.TRUE, transactions.execute(s -> accounts.claimEmail(winner, alias)));
        } finally {
            pool.shutdownNow();
            jdbc.update("DELETE FROM user_email_claim WHERE mailbox_hash = UNHEX(SHA2(?, 256))", address);
        }
    }

    private Callable<Boolean> contender(long id, String address, CountDownLatch ready) {
        return () -> {
            ready.countDown();
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            return transactions.execute(s -> accounts.claimEmail(id, address));
        };
    }

    @Test
    void failedTransactionReleasesNewClaimAndLeavesOtherDomainsUnfolded() {
        String base = UUID.randomUUID().toString();
        String first = base + "+first@example.org";
        String second = base + "+second@example.org";
        transactions.executeWithoutResult(status -> {
            assertTrue(accounts.claimEmail(11, first));
            assertTrue(accounts.claimEmail(22, second));
            status.setRollbackOnly();
        });
        assertFalse(accounts.isEmailClaimedByOther(first, null));
        assertFalse(accounts.isEmailClaimedByOther(second, null));
        assertEquals("a.b+tag@work.example", RegistrationEmailAddress.mailboxKey(" A.B+TAG@work.example "));
    }
}
