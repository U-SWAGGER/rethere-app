package com.rethere.list;

import com.rethere.place.Appearance;
import com.rethere.place.Place;
import com.rethere.place.PlaceRepository;
import com.rethere.user.CurrentUser;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 저장한 곳과 나만의 목록. 다른 사람의 목록은 없는 번호와 똑같이 404다. */
@RestController
@RequestMapping("/api/lists")
class ListController {

    static final int NAME_MAX = 20;
    static final String DEFAULT_NAME = "저장한 곳";

    private final JdbcClient jdbc;
    private final PlaceRepository places;
    private final CurrentUser currentUser;

    ListController(JdbcClient jdbc, PlaceRepository places, CurrentUser currentUser) {
        this.jdbc = jdbc;
        this.places = places;
        this.currentUser = currentUser;
    }

    /** lists의 첫 번째는 늘 기본 목록이다. places는 저장한 곳 전부이고 최근에 저장한 것부터다. */
    record Lists(List<PlaceList> lists, List<SavedPlace> places) {
    }

    record PlaceList(Integer id, String name, boolean isDefault, List<Integer> placeIds) {
    }

    /** 저장한 뒤에 숨긴 곳은 "볼 수 없는 장소"다. placeId만 있고 나머지는 null이거나 비어 있다. 번호는 뺄 때 쓴다. */
    record SavedPlace(Integer placeId, String name, String address, Place.VisitState visitState, String access,
            LocalDate lastCheckedOn, List<Work> works) {
    }

    record Work(Integer id, String title) {
    }

    record Created(int id) {
    }

    record NewList(String name) {
    }

    private record ListRow(Integer id, String name, boolean isDefault) {
    }

    private record Entry(Integer listId, Integer placeId) {
    }

    @GetMapping
    @Transactional
    public Lists list() {
        int me = currentUser.get().getId();
        List<ListRow> rows = rows(me);
        if (rows.isEmpty()) {
            lockDefault(me);
            rows = rows(me);
        }
        Map<Integer, List<Integer>> placeIds = jdbc.sql("""
                SELECT lp.list_id, lp.place_id FROM list_places lp JOIN lists l ON l.id = lp.list_id
                WHERE l.user_id = ? ORDER BY lp.added_at DESC, lp.place_id DESC
                """).param(me).query(Entry.class).list().stream()
                .collect(Collectors.groupingBy(Entry::listId, Collectors.mapping(Entry::placeId, Collectors.toList())));
        return new Lists(rows.stream()
                .map(l -> new PlaceList(l.id(), l.name(), l.isDefault(), placeIds.getOrDefault(l.id(), List.of()))).toList(),
                saved(placeIds.getOrDefault(rows.getFirst().id(), List.of())));
    }

    /** 이름은 20자까지다. 같은 이름의 목록이 있으면 409다. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Created create(@RequestBody NewList request) {
        int me = currentUser.get().getId();
        String name = request.name() == null ? "" : request.name().replaceAll("^[\\s\\p{Z}]+|[\\s\\p{Z}]+$", "");
        // \p{Cs}는 짝이 없는 이모지 반쪽이다. DB에 넣을 수 없다
        if (name.matches("[\\s\\p{Z}\\p{Cf}]*") || name.matches("(?s).*[\\p{Cc}\\p{Cs}].*") || name.length() > NAME_MAX) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "이름은 1자부터 20자까지다");
        }
        // 기본 목록이 먼저 있어야 같은 이름을 막는다
        lockDefault(me);
        return new Created(jdbc.sql("INSERT INTO lists (user_id, name) VALUES (?, ?) ON CONFLICT DO NOTHING RETURNING id")
                .params(me, name).query(Integer.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "같은 이름의 목록이 있다")));
    }

    /** 목록만 지운다. 저장한 곳은 남는다. 기본 목록이면 409다. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void delete(@PathVariable int id) {
        int me = currentUser.get().getId();
        if (requireMine(id, me) == lockDefault(me)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "기본 목록은 지울 수 없다");
        }
        jdbc.sql("DELETE FROM lists WHERE id = ?").param(id).update();
    }

    /** 다른 목록에 넣으면 "저장한 곳"에도 들어간다. 이미 있으면 그대로 둔다. 볼 수 없는 장소는 404다. */
    @PutMapping("/{id}/places/{placeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void add(@PathVariable int id, @PathVariable int placeId) {
        int me = currentUser.get().getId();
        int saved = lockDefault(me);
        requireMine(id, me);
        places.findVisible(placeId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        jdbc.sql("""
                INSERT INTO list_places (list_id, place_id) SELECT id, ? FROM lists WHERE id IN (?, ?)
                ON CONFLICT DO NOTHING
                """).params(placeId, id, saved).update();
    }

    /** "저장한 곳"에서 빼면 다른 목록에서도 빠진다. 나중에 숨긴 장소도 뺄 수 있다. 목록에 없으면 아무 일도 없다. */
    @DeleteMapping("/{id}/places/{placeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void remove(@PathVariable int id, @PathVariable int placeId) {
        int me = currentUser.get().getId();
        boolean all = lockDefault(me) == requireMine(id, me);
        jdbc.sql("""
                DELETE FROM list_places WHERE place_id = :place
                AND list_id IN (SELECT id FROM lists WHERE user_id = :me AND (:all OR id = :id))
                """).param("place", placeId).param("me", me).param("all", all).param("id", id).update();
    }

    private List<ListRow> rows(int me) {
        return jdbc.sql("SELECT id, name, is_default FROM lists WHERE user_id = ? ORDER BY is_default DESC, id")
                .param(me).query(ListRow.class).list();
    }

    /** 기본 목록의 번호. 없으면 만든다. 넣기와 빼기가 겹쳐도 어긋나지 않게 줄을 잠근다. */
    private int lockDefault(int me) {
        return jdbc.sql("""
                INSERT INTO lists (user_id, name, is_default) VALUES (?, ?, true)
                ON CONFLICT (user_id) WHERE is_default DO UPDATE SET name = EXCLUDED.name RETURNING id
                """).params(me, DEFAULT_NAME).query(Integer.class).single();
    }

    private int requireMine(int id, int me) {
        return jdbc.sql("SELECT id FROM lists WHERE id = ? AND user_id = ?").params(id, me).query(Integer.class)
                .optional().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private List<SavedPlace> saved(List<Integer> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Integer, Place> visible = places.findAllVisible(ids).stream()
                .collect(Collectors.toMap(Place::getId, Function.identity()));
        Map<Integer, List<Work>> works = places.findAppearancesIn(ids).stream()
                .collect(Collectors.groupingBy(a -> a.getPlace().getId(),
                        Collectors.mapping(Appearance::getWork,
                                Collectors.mapping(w -> new Work(w.getId(), w.getTitle()), Collectors.toList()))));
        return ids.stream().map(id -> {
            Place p = visible.get(id);
            return p == null ? new SavedPlace(id, null, null, null, null, null, List.of())
                    : new SavedPlace(id, p.getName(), p.getAddress(), p.getVisitState(), p.getAccess(),
                            p.getLastCheckedOn(), works.getOrDefault(id, List.of()));
        }).toList();
    }
}
