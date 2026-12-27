package com.rethere.trip;

import com.rethere.place.Place;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 보기 링크. 만든 사람이 보내고, 받은 사람은 로그인하지 않아도 본다. 고칠 수는 없다. */
@RestController
class SharedTripController {

    private final JdbcClient jdbc;
    private final TripAccess access;
    private final TripPlaces places;

    SharedTripController(JdbcClient jdbc, TripAccess access, TripPlaces places) {
        this.jdbc = jdbc;
        this.access = access;
        this.places = places;
    }

    record ShareLink(UUID key) {
    }

    private record Found(Integer id, String title, LocalDate startDate, LocalDate endDate) {
    }

    /** 누구나 보는 것이다. 정산, 메모, 일행의 이름, 여행 번호를 넣지 않는다. */
    record SharedTrip(String title, LocalDate startDate, LocalDate endDate, List<SharedPlace> places) {
    }

    /**
     * 값의 뜻은 TripPlaces.Item과 같다. kind는 PLACE나 MEAL이다.
     * 항목별 메모는 예약 번호나 주소일 수 있어서 넣지 않는다.
     */
    record SharedPlace(Integer day, LocalDate date, String time, String kind, Integer placeId, String name,
            Place.VisitState visitState, String access, BigDecimal latitude, BigDecimal longitude,
            TripPlaces.ClosedDays closedDays) {
    }

    /** 이미 만들었으면 같은 키를 준다. 보낸 링크가 계속 열려야 한다. */
    @PostMapping("/api/trips/{tripId}/share")
    ShareLink share(@PathVariable int tripId) {
        access.requireOwner(tripId);
        return new ShareLink(jdbc.sql("""
                UPDATE trips SET share_key = COALESCE(share_key, gen_random_uuid())
                WHERE id = ? AND deleted_at IS NULL RETURNING share_key
                """).param(tripId).query(UUID.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
    }

    /** 없는 키, 모양이 틀린 키, 지운 여행의 키는 모두 404다. */
    @GetMapping("/api/shared/{key}")
    SharedTrip get(@PathVariable String key) {
        Found trip = jdbc.sql("""
                SELECT id, title, start_date, start_date + days - 1 AS end_date
                FROM trips WHERE share_key::text = ? AND deleted_at IS NULL
                """).param(key).query(Found.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return new SharedTrip(trip.title(), trip.startDate(), trip.endDate(),
                places.of(trip.id()).stream().filter(SharedTripController::isOpen).map(SharedTripController::shared).toList());
    }

    /** 숙소는 있다는 것도 알리지 않는다. "기타"는 숙소를 적었을 수 있어서 함께 뺀다. 볼 수 없는 장소는 자리도 남기지 않는다. */
    private static boolean isOpen(TripPlaces.Item item) {
        return !item.hidden() && (item.kind().equals("PLACE") || item.kind().equals("MEAL"));
    }

    private static SharedPlace shared(TripPlaces.Item i) {
        return new SharedPlace(i.day(), i.date(), i.time(), i.kind(), i.placeId(), i.name(), i.visitState(), i.access(),
                i.latitude(), i.longitude(), i.closedDays());
    }
}
