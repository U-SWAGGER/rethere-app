package com.rethere.notification;

import com.rethere.user.CurrentUser;
import java.sql.Types;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 내 알림 설정. 바꾼 적이 없으면 새 소식만 빼고 모두 받는다. 이미 온 알림은 꺼도 알림함에 남는다. */
@RestController
@RequestMapping("/api/me/notification-settings")
class NotificationSettingsController {

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;
    private final NotificationSender notifications;
    private final Clock clock;

    NotificationSettingsController(JdbcClient jdbc, CurrentUser currentUser, NotificationSender notifications,
            Clock clock) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
        this.notifications = notifications;
        this.clock = clock;
    }

    /**
     * reviewRequest는 다녀온 다음 날의 리뷰 요청, tripEdited는 일행이 일정을 고쳤을 때다.
     * newsAgreedAt은 새 소식을 받겠다고 한 때이고, 받지 않으면 null이다.
     */
    record Settings(boolean reviewRequest, boolean tripEdited, OffsetDateTime newsAgreedAt) {
    }

    /** 바꿀 것만 보낸다. */
    record Change(Boolean reviewRequest, Boolean tripEdited, Boolean news) {
    }

    @GetMapping
    Settings get() {
        return jdbc.sql("SELECT review_request, trip_edited, CASE WHEN " + NotificationSender.READS_NEWS
                + " THEN news_agreed_at END AS news_agreed_at FROM notification_settings WHERE user_id = :me")
                .param("now", clock.instant().atOffset(ZoneOffset.UTC)).param("me", currentUser.get().getId())
                .query(Settings.class).optional().orElse(new Settings(true, true, null));
    }

    /** 새 소식을 끄면 동의한 때를 지운다. 이미 켰는데 또 켜면 처음 동의한 때를 그대로 둔다. */
    @PatchMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void change(@RequestBody Change request) {
        int me = currentUser.get().getId();
        if (request.reviewRequest() == null && request.tripEdited() == null && request.news() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "켤지 끌지 보낸다");
        }
        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
        jdbc.sql("""
                INSERT INTO notification_settings AS s (user_id, review_request, trip_edited, news_agreed_at)
                VALUES (:me, COALESCE(:review, true), COALESCE(:edited, true),
                    CASE WHEN :news THEN CAST(:now AS TIMESTAMPTZ) END)
                ON CONFLICT (user_id) DO UPDATE SET review_request = COALESCE(:review, s.review_request),
                    trip_edited = COALESCE(:edited, s.trip_edited),
                    news_agreed_at = CASE WHEN :news IS NULL OR :news AND s.%s THEN s.news_agreed_at
                        WHEN :news THEN CAST(:now AS TIMESTAMPTZ) END
                """.formatted(NotificationSender.READS_NEWS)).param("me", me)
                .param("review", request.reviewRequest(), Types.BOOLEAN)
                .param("edited", request.tripEdited(), Types.BOOLEAN).param("news", request.news(), Types.BOOLEAN)
                .param("now", now).update();
        // 동의한 결과를 알려야 한다 (정보통신망법 제50조 7항). 동의한 때로 넣어서 또 켜도 하나만 간다
        if (Boolean.TRUE.equals(request.news())) {
            OffsetDateTime agreedAt = jdbc.sql("SELECT news_agreed_at FROM notification_settings WHERE user_id = ?")
                    .param(me).query(OffsetDateTime.class).single();
            notifications.schedule(me, NotificationType.NEWS_AGREED, me, agreedAt.toInstant());
        }
    }
}
