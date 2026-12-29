package com.rethere.place;

import com.rethere.place.application.usecase.PlaceQueryUseCase;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** 다른 컨텍스트에 여는 문. 촬영지를 4계층으로 옮길 때(#160) SQL은 infrastructure로 간다. */
@Component
class PlaceQueries implements PlaceQueryUseCase {

    private final PlaceRepository places;
    private final JdbcClient jdbc;

    PlaceQueries(PlaceRepository places, JdbcClient jdbc) {
        this.places = places;
        this.jdbc = jdbc;
    }

    @Override
    public Optional<PlaceView> findVisible(int id) {
        return places.findVisible(id).map(PlaceQueries::view);
    }

    @Override
    public List<PlaceView> findAllVisible(Collection<Integer> ids) {
        return places.findAllVisible(ids).stream().map(PlaceQueries::view).toList();
    }

    @Override
    public List<PlaceWorkView> works(Collection<Integer> placeIds) {
        return jdbc.sql("""
                SELECT a.place_id, w.id AS work_id, w.title FROM appearances a JOIN works w ON w.id = a.work_id
                WHERE a.place_id = ANY (:ids) AND a.visibility <> '숨김' ORDER BY w.id
                """).param("ids", placeIds.toArray(Integer[]::new)).query(PlaceWorkView.class).list();
    }

    @Override
    public List<PlaceLabelView> labels(Collection<Integer> ids) {
        return jdbc.sql("""
                SELECT id, name,
                       visibility <> '숨김' AND (location_visibility = 'EXACT' OR COALESCE(notice, '') <> '') AS open
                FROM places WHERE id = ANY (:ids)
                """).param("ids", ids.toArray(Integer[]::new)).query(PlaceLabelView.class).list();
    }

    private static PlaceView view(Place p) {
        return new PlaceView(p.getId(), p.getName(), p.getVisitState().name(), p.getAccess(), p.getLatitude(),
                p.getLongitude(), p.isLocationOpen());
    }
}
