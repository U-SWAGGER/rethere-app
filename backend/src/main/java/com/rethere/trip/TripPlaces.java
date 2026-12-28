package com.rethere.trip;

import com.rethere.place.Place;
import com.rethere.place.PlaceRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** 여행에 담은 것을 읽는다. 권한은 확인하지 않는다. 부르는 쪽이 먼저 확인한다. */
@Component
class TripPlaces {

    private final JdbcClient jdbc;
    private final PlaceRepository places;

    TripPlaces(JdbcClient jdbc, PlaceRepository places) {
        this.jdbc = jdbc;
        this.places = places;
    }

    /**
     * day와 date가 null이면 날짜를 안 정한 것이다. time은 "09:30" 모양이고 없으면 null이다.
     * kind는 촬영지면 PLACE, 아니면 LODGING, MEAL, ETC다. 촬영지가 아니면 placeId부터 longitude까지에서 name만 있다.
     * closedDays가 null이면 휴무일을 모른다. warnings는 지금 날짜에 알릴 경고이고, warningChecked는 그것을 보고 그대로 두기로 했는지다.
     * hidden이면 "볼 수 없는 장소"다. 이름과 위치, 장소 번호를 주지 않는다. memo는 일행이 적은 것이라 그대로 준다.
     */
    record Item(Integer id, Integer day, LocalDate date, String time, String kind, boolean hidden, Integer placeId,
            String name, Place.VisitState visitState, String access, BigDecimal latitude, BigDecimal longitude,
            String memo, ClosedDays closedDays, List<Warning> warnings, boolean warningChecked) {

        /** 다른 여행으로 담아갈 수 있는 촬영지인가. 볼 수 없거나 없어진 곳은 뺀다. */
        boolean isCopyable() {
            return kind.equals("PLACE") && !hidden && visitState != Place.VisitState.GONE;
        }
    }

    /** checked는 확인한 때다. 화면에 함께 보여준다. */
    record ClosedDays(String days, String checked) {
    }

    /** CLOSED는 매주 쉬는 요일과 날짜가 겹치는 것, RESTRICTED는 사유지나 통제다. 비교할 수 없는 휴무일은 경고하지 않는다. */
    enum Warning { CLOSED, RESTRICTED }

    private record Row(Integer id, Integer day, LocalDate date, String time, Integer placeId, String name, String kind,
            String memo, boolean warningChecked) {
    }

    /** 담을 수 있는 장소에만 경고한다. date는 null일 수 있다. */
    static List<Warning> warnings(Place p, LocalDate date) {
        List<Warning> found = new ArrayList<>();
        if (p.isAddable() && p.getVisitState() != Place.VisitState.GONE) {
            if (date != null && p.isClosedOn(date)) {
                found.add(Warning.CLOSED);
            }
            if (p.getVisitState() == Place.VisitState.BLOCKED) {
                found.add(Warning.RESTRICTED);
            }
        }
        return found;
    }

    /** 날짜와 순서대로 준다. 날짜를 안 정한 것은 맨 뒤다. */
    List<Item> of(int tripId) {
        List<Row> rows = jdbc.sql("""
                SELECT p.id, p.day, t.start_date + p.day - 1 AS date, to_char(p.visit_time, 'HH24:MI') AS time,
                       p.place_id, p.name, p.kind, p.memo, p.warning_checked
                FROM trip_places p JOIN trips t ON t.id = p.trip_id
                WHERE p.trip_id = ? ORDER BY p.day NULLS LAST, p.position, p.id
                """).param(tripId).query(Row.class).list();
        List<Integer> ids = rows.stream().map(Row::placeId).filter(Objects::nonNull).distinct().toList();
        Map<Integer, Place> visible = ids.isEmpty() ? Map.of()
                : places.findAllVisible(ids).stream().collect(Collectors.toMap(Place::getId, Function.identity()));
        return rows.stream().map(r -> item(r, visible.get(r.placeId() == null ? -1 : r.placeId()))).toList();
    }

    private static Item item(Row r, Place p) {
        if (r.placeId() == null) {
            return new Item(r.id(), r.day(), r.date(), r.time(), r.kind(), false, null, r.name(), null, null, null, null,
                    r.memo(), null, List.of(), false);
        }
        // 담은 뒤에 숨김이나 출입 불가로 바뀐 곳은 자리만 남긴다. 없어진 곳은 알려주고 빼게 하려고 이름을 준다 (docs/11)
        if (p == null || !(p.isAddable() || p.getVisitState() == Place.VisitState.GONE)) {
            return new Item(r.id(), r.day(), r.date(), r.time(), "PLACE", true, null, null, null, null, null, null,
                    r.memo(), null, List.of(), false);
        }
        return new Item(r.id(), r.day(), r.date(), r.time(), "PLACE", false, p.getId(), p.getName(), p.getVisitState(),
                p.getAccess(), p.getLatitude(), p.getLongitude(), r.memo(),
                p.getClosedDays() == null ? null : new ClosedDays(p.getClosedDays(), p.getClosedDaysChecked()),
                warnings(p, r.date()), r.warningChecked());
    }
}
