package com.rethere.notification;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 관리자가 새 소식을 보낸다. 관리자인지는 SecurityConfig가 /api/admin 전체에서 확인한다. */
@RestController
@RequestMapping("/api/admin/news")
class AdminNewsController {

    static final int TITLE_MAX = 50;
    static final int NOTE_MAX = 100;
    static final int PATH_MAX = 200;

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    private final JdbcClient jdbc;
    private final NotificationSender notifications;
    private final Clock clock;

    AdminNewsController(JdbcClient jdbc, NotificationSender notifications, Clock clock) {
        this.jdbc = jdbc;
        this.notifications = notifications;
        this.clock = clock;
    }

    record NewsInput(String title, String note, String path) {
    }

    /** people은 받은 사람 수다. 그 뒤에 탈퇴한 사람은 빠진다. */
    record SentNews(int id, String title, String note, String path, Instant sentAt, int people) {
    }

    /** agreed는 지금 보내면 받을 사람 수다. */
    record News(int agreed, List<SentNews> sent) {
    }

    record Result(int people) {
    }

    /** 보낸 소식을 최근 것부터 50개까지 준다. */
    @GetMapping
    News list() {
        return new News(notifications.countNewsReaders(clock.instant()), jdbc.sql("""
                SELECT id, title, note, path, sent_at,
                       (SELECT count(*) FROM notifications n WHERE n.type = 'NEWS' AND n.target_id = news.id) AS people
                FROM news ORDER BY sent_at DESC, id DESC LIMIT 50
                """).query(SentNews.class).list());
    }

    /**
     * 동의한 사람 모두에게 바로 보낸다. 되돌릴 수 없다. 값이 틀리면 400이다.
     * 밤(오후 9시~오전 8시)이거나, 똑같은 소식을 이미 보냈거나, 받을 사람이 없으면 409이고 아무것도 남지 않는다.
     */
    @PostMapping
    @Transactional
    public Result send(@RequestBody NewsInput input) {
        String title = clean(input.title(), TITLE_MAX);
        String note = clean(input.note(), NOTE_MAX);
        String path = clean(input.path(), PATH_MAX);
        // 우리 사이트 안의 주소만 쓴다. //다른사이트.com 이나 /\다른사이트.com 은 밖으로 나가는 주소다
        if (!path.matches("/(?![/\\\\])\\S*")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "주소는 /로 시작하는 우리 화면이어야 한다");
        }
        Instant now = clock.instant();
        // 밤에 광고를 보내려면 동의를 따로 받아야 한다 (정보통신망법 제50조 3항)
        int hour = now.atZone(KOREA).getHour();
        if (hour >= 21 || hour < 8) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "밤에는 보낼 수 없다");
        }
        if (notifications.countNewsReaders(now) == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "받을 사람이 없다");
        }
        int id = jdbc.sql("""
                INSERT INTO news (title, note, path, sent_at) VALUES (?, ?, ?, ?) ON CONFLICT DO NOTHING RETURNING id
                """).params(title, note, path, now.atOffset(ZoneOffset.UTC)).query(Integer.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "이미 보낸 소식이다"));
        return new Result(notifications.sendNews(id, now));
    }

    private static String clean(String input, int max) {
        String text = input == null ? "" : input.strip();
        if (text.isEmpty() || text.length() > max || text.matches("(?s).*\\p{Cc}.*")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "빈 글, 줄바꿈이 있는 글, " + max + "자를 넘는 글은 보낼 수 없다");
        }
        return text;
    }
}
