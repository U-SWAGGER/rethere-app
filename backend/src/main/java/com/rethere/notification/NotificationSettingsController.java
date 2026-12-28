package com.rethere.notification;

import com.rethere.user.CurrentUser;
import java.sql.Types;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 내 알림 설정. 바꾼 적이 없으면 모두 받는다. 이미 온 알림은 꺼도 알림함에 남는다. */
@RestController
@RequestMapping("/api/me/notification-settings")
class NotificationSettingsController {

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;

    NotificationSettingsController(JdbcClient jdbc, CurrentUser currentUser) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
    }

    /** reviewRequest는 다녀온 다음 날의 리뷰 요청, tripEdited는 일행이 일정을 고쳤을 때다. 바꿀 때는 바꿀 것만 보낸다. */
    record Settings(Boolean reviewRequest, Boolean tripEdited) {
    }

    @GetMapping
    Settings get() {
        return jdbc.sql("SELECT review_request, trip_edited FROM notification_settings WHERE user_id = ?")
                .param(currentUser.get().getId()).query(Settings.class).optional().orElse(new Settings(true, true));
    }

    @PatchMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void change(@RequestBody Settings request) {
        int me = currentUser.get().getId();
        if (request.reviewRequest() == null && request.tripEdited() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "켤지 끌지 보낸다");
        }
        jdbc.sql("""
                INSERT INTO notification_settings AS s (user_id, review_request, trip_edited)
                VALUES (:me, COALESCE(:review, true), COALESCE(:edited, true))
                ON CONFLICT (user_id) DO UPDATE SET review_request = COALESCE(:review, s.review_request),
                    trip_edited = COALESCE(:edited, s.trip_edited)
                """).param("me", me).param("review", request.reviewRequest(), Types.BOOLEAN)
                .param("edited", request.tripEdited(), Types.BOOLEAN).update();
    }
}
