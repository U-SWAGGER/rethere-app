package com.rethere.notification;

import com.rethere.place.Place;
import com.rethere.place.PlaceRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 다녀온 다음 날 오후 1시(한국 시각)에 리뷰를 부탁한다. 한 여행의 하루는 알림 하나로 묶는다.
 * 미리 넣어 두지 않고 보낼 때의 일정을 본다. 그래서 일정을 고치거나 여행을 지워도 예약을 고칠 일이 없다.
 */
@Component
class ReviewRequests {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    private static final int HOUR = 13;

    private final JdbcClient jdbc;
    private final PlaceRepository places;
    private final NotificationSender notifications;

    ReviewRequests(JdbcClient jdbc, PlaceRepository places, NotificationSender notifications) {
        this.jdbc = jdbc;
        this.places = places;
        this.notifications = notifications;
    }

    private record Unwritten(int userId, int tripId, int placeId) {
    }

    private record Target(int userId, int tripId) {
    }

    // 1시에 한 번만 돌면 그때 서버가 꺼져 있을 때 알림이 가지 않는다. 다음 날 1시 전에만 켜지면 늦게라도 간다
    @Scheduled(initialDelay = 1, fixedDelay = 1, timeUnit = TimeUnit.MINUTES)
    @Transactional
    public void send() {
        send(Instant.now());
    }

    void send(Instant now) {
        // 오후 1시가 지나면 어제, 그 전이면 그저께 다녀온 곳이다
        LocalDate day = now.atZone(KOREA).minusHours(HOUR).toLocalDate().minusDays(1);
        Instant sendAt = day.plusDays(1).atTime(HOUR, 0).atZone(KOREA).toInstant();
        // 리뷰를 쓴 곳인지는 여행 기록과 같은 기준으로 본다 (TripLogController.rows)
        List<Unwritten> unwritten = jdbc.sql("""
                SELECT m.user_id, t.id AS trip_id, p.place_id
                FROM trips t
                JOIN trip_members m ON m.trip_id = t.id AND m.status = 'JOINED'
                JOIN trip_places p ON p.trip_id = t.id AND p.place_id IS NOT NULL
                WHERE t.deleted_at IS NULL AND t.start_date + p.day - 1 = :day
                AND NOT EXISTS (SELECT 1 FROM notifications n
                    WHERE n.user_id = m.user_id AND n.type = 'REVIEW_REQUEST' AND n.target_id = t.id
                    AND n.send_at = :sendAt)
                AND NOT EXISTS (SELECT 1 FROM reviews r
                    WHERE r.user_id = m.user_id AND r.place_id = p.place_id AND r.deleted_at IS NULL
                    AND (r.trip_id = t.id
                        OR r.trip_id IS NULL AND r.visited_on BETWEEN t.start_date AND t.start_date + t.days - 1))
                """).param("day", day).param("sendAt", sendAt.atOffset(ZoneOffset.UTC)).query(Unwritten.class).list();
        if (unwritten.isEmpty()) {
            return;
        }
        // 숨긴 곳, 위치를 공개하지 않는 곳은 리뷰를 받지 않고, 없어진 곳에는 갈 수 없다
        Set<Integer> open = places.findAllVisible(unwritten.stream().map(Unwritten::placeId).distinct().toList())
                .stream().filter(p -> p.isLocationOpen() && p.getVisitState() != Place.VisitState.GONE)
                .map(Place::getId).collect(Collectors.toSet());
        unwritten.stream().filter(u -> open.contains(u.placeId())).map(u -> new Target(u.userId(), u.tripId()))
                .distinct().forEach(t -> notifications.schedule(t.userId(), NotificationType.REVIEW_REQUEST,
                        t.tripId(), sendAt));
    }
}
