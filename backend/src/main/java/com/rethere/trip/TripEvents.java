package com.rethere.trip;

import com.rethere.global.log.RequestId;
import com.rethere.notification.NotificationSender;
import com.rethere.notification.NotificationType;
import com.rethere.user.CurrentUser;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter.SseEventBuilder;

/**
 * 일정이 바뀌었다고 열어 둔 일행의 화면에 알린다. 무엇이 바뀌었는지는 보내지 않는다. 화면이 GET /api/trips/{번호}로 다시 읽고,
 * 권한도 그때 다시 본다.
 *
 * <p>연결은 이 서버의 메모리에만 있다. 서버를 여러 대로 늘리면 다른 서버에 연결한 일행에게는 가지 않는다.
 */
@RestController
public class TripEvents {

    private static final Logger log = LoggerFactory.getLogger(TripEvents.class);

    private record Connection(int tripId, int userId, SseEmitter emitter) {
    }

    private final Set<Connection> connections = ConcurrentHashMap.newKeySet();
    // 저장한 사람의 응답이 일행의 연결을 기다리지 않게 따로 보낸다. 하나라서 보내는 순서가 바뀌지 않는다
    private final ExecutorService sender = Executors.newSingleThreadExecutor();
    private final JdbcClient jdbc;
    private final TripAccess access;
    private final CurrentUser currentUser;
    private final NotificationSender notifications;

    TripEvents(JdbcClient jdbc, TripAccess access, CurrentUser currentUser, NotificationSender notifications,
            MeterRegistry meters) {
        this.jdbc = jdbc;
        this.access = access;
        this.currentUser = currentUser;
        this.notifications = notifications;
        meters.gauge("rethere.trip.events.connections", connections, Set::size);
    }

    /** 참여한 일행만 연결한다. 끊길 때까지 열어 두고, 바뀔 때마다 "changed"를 보낸다. */
    @GetMapping(path = "/api/trips/{tripId}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter connect(@PathVariable int tripId) throws IOException {
        var connection = new Connection(tripId, currentUser.get().getId(), new SseEmitter(0L));
        // 먼저 넣고 권한을 본다. 순서가 반대면 그사이에 내보낸 사람의 연결이 남는다
        connections.add(connection);
        try {
            access.requireMember(tripId);
        } catch (RuntimeException e) {
            connections.remove(connection);
            throw e;
        }
        connection.emitter().onCompletion(() -> connections.remove(connection));
        // 보낼 것이 없어도 연결됐다는 것을 바로 알린다
        connection.emitter().send(SseEmitter.event().comment("connected"));
        return connection.emitter();
    }

    /**
     * 일정을 고친 곳에서 부른다. 고친 사람과 시각을 적고, 열어 둔 화면과 다른 일행의 알림함에 알린다. member는 일행 번호(trip_members)다.
     * 알림은 합치지 않고 고칠 때마다 쌓는다 [결정, 2026-12-28].
     */
    void edited(int tripId, int member) {
        jdbc.sql("UPDATE trips SET updated_by = ?, updated_at = now() WHERE id = ?").params(member, tripId).update();
        int editor = jdbc.sql("SELECT user_id FROM trip_members WHERE id = ?").param(member).query(Integer.class).single();
        jdbc.sql("SELECT user_id FROM trip_members WHERE trip_id = ? AND status = 'JOINED' AND id <> ? ORDER BY user_id")
                .params(tripId, member).query(Integer.class).list()
                .forEach(user -> notifications.send(user, NotificationType.TRIP_EDITED, tripId, editor));
        changed(tripId);
    }

    /**
     * 일정이나 일행을 바꾸는 곳에서 부른다. 트랜잭션 안이면 저장이 끝난 뒤에 보내고, 되돌려지면 보내지 않는다.
     * 나갔거나 내보내진 사람의 연결과 지운 여행의 연결은 이때 끊는다.
     */
    public void changed(int tripId) {
        // 다른 스레드에서 보내다 실패해도 어느 요청이었는지 알 수 있게 번호를 함께 넘긴다
        Runnable push = RequestId.carry(() -> push(tripId, SseEmitter.event().data("changed")));
        Runnable send = () -> sender.execute(push);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }

    /**
     * 조용한 연결을 중간의 서버가 끊지 않게 하고, 이미 닫힌 연결과 탈퇴한 사람의 연결을 정리한다.
     * 화면은 이것이 한참 오지 않으면 끊긴 것으로 보고 다시 연결한다. 주석으로 보내면 화면의 코드가 볼 수 없다.
     */
    @Scheduled(fixedRate = 20, timeUnit = TimeUnit.SECONDS)
    void keepAlive() {
        connections.stream().map(Connection::tripId).distinct()
                .forEach(tripId -> sender.execute(() -> push(tripId, SseEmitter.event().name("alive").data("alive"))));
    }

    /** 열린 연결이 있으면 서버가 꺼질 때 끝나기를 기다리느라 늦어진다. */
    @EventListener(ContextClosedEvent.class)
    void close() {
        connections.forEach(connection -> connection.emitter().complete());
    }

    /** 위에서 함께 끝내면, 꺼지는 동안 마저 저장하던 요청이 알리지 못해 오류로 끝난다. */
    @PreDestroy
    void stop() {
        sender.shutdown();
    }

    private void push(int tripId, SseEventBuilder event) {
        List<Connection> open = connections.stream().filter(c -> c.tripId() == tripId).toList();
        if (open.isEmpty()) {
            return;
        }
        try {
            Set<Integer> members = access.memberUserIds(tripId);
            var data = event.build();
            for (Connection connection : open) {
                if (!members.contains(connection.userId())) {
                    connections.remove(connection);
                    connection.emitter().complete();
                    continue;
                }
                try {
                    connection.emitter().send(data);
                } catch (IOException | IllegalStateException e) {
                    // 화면을 닫았다. 연결은 서버가 정리한다
                    connections.remove(connection);
                }
            }
        } catch (RuntimeException e) {
            log.warn("일정이 바뀐 것을 알리지 못했다. 여행 {}", tripId, e);
        }
    }
}
