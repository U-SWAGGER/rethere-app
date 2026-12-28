package com.rethere.place;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 촬영지에서 직선거리로 1km 안의 공영주차장. */
@RestController
class ParkingController {

    private static final int PARKING_METERS = 1000;
    private static final int PARKING_COUNT = 3;

    private final PlaceRepository places;
    private final JdbcClient jdbc;

    ParkingController(PlaceRepository places, JdbcClient jdbc) {
        this.places = places;
        this.jdbc = jdbc;
    }

    record ParkingList(List<ParkingLot> items) {
    }

    /** distanceMeters는 직선거리다. receivedOn은 공공데이터를 받은 날이다. */
    record ParkingLot(Integer id, String name, String address, BigDecimal latitude, BigDecimal longitude,
            int distanceMeters, LocalDate receivedOn) {
    }

    private record Row(Integer id, String name, String address, BigDecimal latitude, BigDecimal longitude,
            LocalDate receivedOn) {
    }

    /** 가까운 순서로 3곳. 위치를 공개하지 않는 곳과 없어진 곳은 비어 있다. 거리로 위치를 짐작할 수 있다. */
    @GetMapping("/api/places/{id}/parking")
    ParkingList parking(@PathVariable Integer id) {
        Place place = places.findVisible(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        // 위치를 공개하지 않으면 좌표도 null이다
        if (place.getLatitude() == null || place.getLongitude() == null
                || place.getVisitState() == Place.VisitState.GONE) {
            return new ParkingList(List.of());
        }
        double latitude = place.getLatitude().doubleValue();
        double longitude = place.getLongitude().doubleValue();
        // 위도 1도는 약 111km다. 조금 넓게 찾고 아래에서 거리로 거른다
        double height = PARKING_METERS / 110_000.0;
        double width = height / Math.cos(Math.toRadians(Math.abs(latitude) + height));
        return new ParkingList(jdbc.sql("""
                SELECT id, name, address, latitude, longitude, received_on FROM parking_lots
                WHERE latitude BETWEEN ? AND ? AND longitude BETWEEN ? AND ?
                """).params(latitude - height, latitude + height, longitude - width, longitude + width)
                .query(Row.class).list().stream()
                .map(r -> new ParkingLot(r.id(), r.name(), r.address(), r.latitude(), r.longitude(),
                        PlaceController.meters(latitude, longitude, r.latitude().doubleValue(),
                                r.longitude().doubleValue()), r.receivedOn()))
                .filter(p -> p.distanceMeters() <= PARKING_METERS)
                .sorted(Comparator.comparingInt(ParkingLot::distanceMeters).thenComparing(ParkingLot::id))
                .limit(PARKING_COUNT).toList());
    }
}
