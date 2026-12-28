package com.rethere.place;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface PlaceRepository extends Repository<Place, Integer> {

    interface StatusRow {
        String getExistence();

        String getAccess();

        String getBusiness();
    }

    interface AliasRow {
        Integer getPlaceId();

        String getAlias();
    }

    interface SceneRow {
        Integer getAppearanceId();

        String getDescription();
    }

    interface SourceRow {
        Integer getAppearanceId();

        String getType();

        String getPublishedOn();

        String getUrl();
    }

    /** 숨긴 장소는 없는 번호와 똑같이 비어 있다. 번호로 장소를 찾을 때는 이것을 쓴다. */
    @Query("SELECT p FROM Place p WHERE p.id = :id AND p.visible")
    Optional<Place> findVisible(Integer id);

    /** 번호로 여러 곳을 찾는다. 숨긴 장소는 빠진다. */
    @Query("SELECT p FROM Place p WHERE p.id IN :ids AND p.visible")
    List<Place> findAllVisible(Collection<Integer> ids);

    /** 핀과 같은 순서다: 조회 수가 많은 작품부터, 모르면 맨 뒤 (docs/11). */
    @Query("SELECT a FROM Appearance a JOIN FETCH a.work w JOIN a.place p"
            + " WHERE p.id = :placeId AND p.visible AND a.visible ORDER BY w.yearlyViews DESC NULLS LAST, w.id")
    List<Appearance> findAppearances(Integer placeId);

    /** 여러 장소의 촬영 사실. 숨긴 것은 빠지고, 작품의 순서는 핀과 같다. */
    @Query("SELECT a FROM Appearance a JOIN FETCH a.work w JOIN FETCH a.place p"
            + " WHERE p.id IN :placeIds AND p.visible AND a.visible ORDER BY w.yearlyViews DESC NULLS LAST, w.id")
    List<Appearance> findAppearancesIn(Collection<Integer> placeIds);

    /** 이 작품을 찍은 곳. 숨긴 장소와 숨긴 촬영 사실은 없다. */
    @Query("SELECT a FROM Appearance a JOIN FETCH a.work w JOIN FETCH a.place p"
            + " WHERE w.id = :workId AND p.visible AND a.visible ORDER BY a.id")
    List<Appearance> findPlacesOf(Integer workId);

    /**
     * 목록과 핀에 넣을 촬영 사실 전부. 숨긴 장소와 숨긴 촬영 사실은 없다.
     * 작품은 조회 수가 많은 것부터, 모르면 맨 뒤, 같으면 번호 순서다 (docs/11).
     */
    @Query("SELECT a FROM Appearance a JOIN FETCH a.work w JOIN FETCH a.place p WHERE p.visible AND a.visible"
            + " ORDER BY w.yearlyViews DESC NULLS LAST, w.id, p.id")
    List<Appearance> findAllAppearances();

    /** 위치를 공개하는 장소의 별칭만 준다. */
    @Query(nativeQuery = true, value = "SELECT place_id, alias FROM place_aliases WHERE place_id IN"
            + " (SELECT id FROM places WHERE location_visibility = 'EXACT')")
    List<AliasRow> findAllAliases();

    /** 범위 안의 다른 장소. 핀처럼 위치를 공개하고 보여줄 촬영 사실이 있는 곳만 준다. 없어진 곳은 뺀다. */
    @Query("SELECT p FROM Place p WHERE p.locationOpen AND p.id <> :id AND p.visitState <> :gone"
            + " AND EXISTS (SELECT 1 FROM Appearance a WHERE a.place = p AND a.visible)"
            + " AND p.latitude BETWEEN :south AND :north AND p.longitude BETWEEN :west AND :east")
    List<Place> findAround(Integer id, Place.VisitState gone, double south, double west, double north, double east);

    @Query(nativeQuery = true, value = "SELECT existence, access, business FROM place_status"
            + " WHERE place_id = :placeId")
    Optional<StatusRow> findStatus(Integer placeId);

    /** 위치를 공개하는 장소에서만 부른다. */
    @Query(nativeQuery = true, value = "SELECT alias FROM place_aliases WHERE place_id = :placeId ORDER BY alias")
    List<String> findAliases(Integer placeId);

    /** 다듬은 장면만 준다. 위치를 공개하는 장소에서만 부른다. */
    @Query(nativeQuery = true, value = "SELECT appearance_id, description FROM scenes"
            + " WHERE appearance_id IN (:appearanceIds) AND text_status = '다듬음' ORDER BY id")
    List<SceneRow> findScenes(Collection<Integer> appearanceIds);

    /** 웹 주소만 준다. 위치를 공개하는 장소에서만 부른다. 공식 자료부터, 최근 것부터다. */
    @Query(nativeQuery = true, value = "SELECT appearance_id, source_type AS type, published_on, url FROM sources"
            + " WHERE appearance_id IN (:appearanceIds) AND url ~* '^https?://'"
            + " ORDER BY is_official DESC, published_on DESC NULLS LAST, id")
    List<SourceRow> findSources(Collection<Integer> appearanceIds);
}
