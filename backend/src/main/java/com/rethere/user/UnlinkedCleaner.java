package com.rethere.user;

import java.util.List;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** 카카오에서 연결을 끊고 15일 동안 다시 로그인하지 않은 사람을 탈퇴시킨다. 정지한 계정은 1년 뒤다 [결정, 2026-12-29]. */
@Component
class UnlinkedCleaner {

    private static final Logger log = LoggerFactory.getLogger(UnlinkedCleaner.class);
    private static final String EXPIRED = "unlinked_at <= now() - CASE WHEN blocked_at IS NULL"
            + " THEN interval '15 days' ELSE interval '1 year' END";

    private final JdbcClient jdbc;
    private final Withdrawal withdrawal;
    private final TransactionTemplate transaction;

    UnlinkedCleaner(JdbcClient jdbc, Withdrawal withdrawal, TransactionTemplate transaction) {
        this.jdbc = jdbc;
        this.withdrawal = withdrawal;
        this.transaction = transaction;
    }

    @Scheduled(initialDelay = 10, fixedDelay = 60, timeUnit = TimeUnit.MINUTES)
    void clean() {
        List<Integer> ids = jdbc.sql("SELECT id FROM users WHERE " + EXPIRED + " ORDER BY id").query(Integer.class).list();
        for (int id : ids) {
            try {
                transaction.executeWithoutResult(tx -> withdraw(id));
            } catch (RuntimeException e) {
                // 한 사람이 실패해도 나머지는 지운다. 이 사람은 다음 차례에 다시 한다
                log.warn("연결을 끊은 사람을 탈퇴시키지 못했다: {}", e.getClass().getSimpleName());
            }
        }
    }

    private void withdraw(int id) {
        withdrawal.lock(id);
        // 목록을 읽은 뒤에 다시 로그인했으면 지우지 않는다. 잠근 뒤에 봐야 놓치지 않는다
        boolean expired = jdbc.sql("SELECT EXISTS (SELECT 1 FROM users WHERE id = ? AND " + EXPIRED + ")").param(id)
                .query(Boolean.class).single();
        if (expired) {
            withdrawal.withdraw(id);
            log.info("카카오에서 연결을 끊은 사람을 기한이 지나 탈퇴시켰다");
        }
    }
}
