package com.rethere.place;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import org.hibernate.annotations.Formula;

/**
 * 장소와, 무엇을 내보내도 되는지 정한 규칙 (docs/11, docs/15 3장). 다른 곳에서 조건을 다시 적지 않는다.
 * 조회할 때는 JPQL에서 {@code p.visible}, {@code p.locationOpen}, {@code p.addable}로 거른다.
 * 읽은 뒤에는 {@code isVisible()}처럼 부른다. 값을 고친 뒤에는 다시 읽어야 바뀐다.
 * 내보내면 안 되는 값은 get 메서드가 null로 준다.
 */
@Entity
@Table(name = "places")
public class Place {

    /**
     * 지금 갈 수 있는가. OPEN은 출입이 자유나 유료·예약이다. 리뷰와 확인한 날은 보지 않는다 [결정, 2026-12-28]. BLOCKED는 불가, 통제, 사유지다. GONE은 없어진 촬영지다.
     * 나머지는 WAITING이고 화면에 "확인 중"으로 보여준다.
     */
    public enum VisitState { OPEN, WAITING, BLOCKED, GONE }

    /**
     * 확인 아이콘 [결정, 2026-12-30] (docs/04 규칙 3). OFFICIAL은 공식 자료가 있는 곳, UNOFFICIAL은 언론 기사나 블로그를
     * 관리자가 확인한 곳, UNVERIFIED는 아직 확인하지 못한 곳이다. DB에는 자동, 관리자, 없음으로 적혀 있다.
     */
    public enum Check {
        OFFICIAL("자동"), UNOFFICIAL("관리자"), UNVERIFIED("없음");

        final String icon;

        Check(String icon) {
            this.icon = icon;
        }

        static Check of(String icon) {
            return Arrays.stream(values()).filter(c -> c.icon.equals(icon)).findFirst().orElseThrow();
        }
    }

    // 위치를 공개하지 않는 곳은 승인한 안내가 없으면 통째로 뺀다
    private static final String VISIBLE =
            "(visibility <> '숨김' AND (location_visibility = 'EXACT' OR COALESCE(notice, '') <> ''))";
    private static final String LOCATION_OPEN = "(" + VISIBLE + " AND location_visibility = 'EXACT')";
    private static final String ADDABLE = "(" + VISIBLE + " AND visibility = '보임' AND NOT EXISTS ("
            + "SELECT 1 FROM place_status s WHERE s.place_id = id AND s.access = '불가'))";
    private static final String ACCESS = "(SELECT s.access FROM place_status s WHERE s.place_id = id)";
    private static final String LAST_CHECKED = "(SELECT s.last_checked_on FROM place_status s WHERE s.place_id = id)";
    private static final String VISIT_STATE = "(CASE WHEN visibility = '없어진 촬영지' OR EXISTS ("
            + "SELECT 1 FROM place_status s WHERE s.place_id = id AND s.existence = '없어짐') THEN 'GONE'"
            + " WHEN " + ACCESS + " IN ('불가', '통제', '사유지') THEN 'BLOCKED'"
            + " WHEN " + ACCESS + " IN ('자유', '유료·예약') THEN 'OPEN'"
            + " ELSE 'WAITING' END)";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private String name;
    private String address;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private String placeType;
    private String closedDays;
    private String closedDaysSource;
    private String closedDaysChecked;
    private String notice;
    private String visibility;
    private String locationVisibility;
    private String checkIcon;
    private boolean needsNewAddress;

    @Formula(VISIBLE)
    private boolean visible;

    @Formula(LOCATION_OPEN)
    private boolean locationOpen;

    @Formula(ADDABLE)
    private boolean addable;

    @Formula(ACCESS)
    private String access;

    @Formula(LAST_CHECKED)
    private LocalDate lastCheckedOn;

    @Formula(VISIT_STATE)
    @Enumerated(EnumType.STRING)
    private VisitState visitState;

    protected Place() {
    }

    /** 보여도 되는가. 거짓이면 없는 장소로 다룬다. */
    public boolean isVisible() {
        return visible;
    }

    /** 정확한 위치를 알려도 되는가. 거짓이면 핀, 지도 링크, 거리, 별칭, 장면, 출처를 주지 않는다. */
    public boolean isLocationOpen() {
        return locationOpen;
    }

    /** 일정에 담아도 되는가. 위치를 공개하는지와는 상관없다. */
    public boolean isAddable() {
        return addable;
    }

    /** 없어진 촬영지인가. */
    public boolean isGone() {
        return "없어진 촬영지".equals(visibility);
    }

    /** 지금 갈 수 있는가. 조회할 때는 {@code p.visitState}로 거른다. */
    public VisitState getVisitState() {
        return visitState;
    }

    /** 출입. 자유, 유료·예약, 사유지, 통제, 불가, 모름 가운데 하나다. */
    public String getAccess() {
        return access == null ? "모름" : access;
    }

    /** 리뷰로 마지막에 확인한 날. 방문 가능한지와는 상관없다. 없으면 null이다. */
    public LocalDate getLastCheckedOn() {
        return locationOpen ? lastCheckedOn : null;
    }

    /** 확인 아이콘. 작품마다가 아니라 장소마다 하나다 [결정, 2026-12-28]. 위치를 공개하지 않으면 붙이지 않으므로 null이다. */
    public Check getCheck() {
        return locationOpen ? Check.of(checkIcon) : null;
    }

    public Integer getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getPlaceType() {
        return placeType;
    }

    public String getNotice() {
        return notice;
    }

    /** AREA_ONLY면 동 이름까지만 DB에 있다. HIDDEN이면 null이다. */
    public String getAddress() {
        return "HIDDEN".equals(locationVisibility) ? null : address;
    }

    /** 주소가 옛 행정구역 이름인가. */
    public boolean isAddressOld() {
        return locationOpen && needsNewAddress;
    }

    public BigDecimal getLatitude() {
        return locationOpen ? latitude : null;
    }

    public BigDecimal getLongitude() {
        return locationOpen ? longitude : null;
    }

    /** 정기 휴무일. null이면 "휴무일 정보 없음"이다. 2022년 자료이거나 출처나 확인한 때를 모르면 주지 않는다. */
    public String getClosedDays() {
        boolean trusted = closedDaysSource != null && !closedDaysSource.startsWith("2022 ")
                && closedDaysChecked != null;
        return locationOpen && trusted ? closedDays : null;
    }

    /** 매주 쉬는 요일인가. 거짓이어도 쉬지 않는다는 뜻은 아니다. 휴무일을 모르거나 비교할 수 없는 글일 수 있다. */
    public boolean isClosedOn(LocalDate date) {
        return getClosedDays() != null && ClosedWeekdays.of(getClosedDays()).contains(date.getDayOfWeek());
    }

    /** 휴무일을 확인한 때. 휴무일과 함께 보여준다. */
    public String getClosedDaysChecked() {
        return getClosedDays() == null ? null : closedDaysChecked;
    }
}
