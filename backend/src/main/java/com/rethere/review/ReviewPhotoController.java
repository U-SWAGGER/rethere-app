package com.rethere.review;

import com.rethere.photo.PhotoCleaner;
import com.rethere.photo.PhotoStorage;
import com.rethere.place.PlaceRepository;
import com.rethere.user.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 리뷰 사진 올리기, 보기, 지우기. 리뷰와 따로 올려서, 사진이 실패해도 글은 남는다. */
@RestController
class ReviewPhotoController {

    static final int MAX = 4;
    static final int MAX_BYTES = 5 * 1024 * 1024;

    private final JdbcClient jdbc;
    private final PlaceRepository places;
    private final CurrentUser currentUser;
    private final PhotoStorage storage;
    private final TransactionTemplate transaction;

    ReviewPhotoController(JdbcClient jdbc, PlaceRepository places, CurrentUser currentUser, PhotoStorage storage,
            TransactionTemplate transaction) {
        this.jdbc = jdbc;
        this.places = places;
        this.currentUser = currentUser;
        this.storage = storage;
        this.transaction = transaction;
    }

    record Created(int id) {
    }

    private record Found(int placeId, UUID file) {
    }

    /**
     * 본문에 사진 파일 하나를 그대로 보낸다. 폼(multipart)으로 받으면 위치가 든 원본이 서버의 임시 폴더에 남을 수 있다.
     *
     * <p>내 리뷰가 아니거나 지웠으면 404, 위치를 공개하지 않는 장소이거나 이미 4장이면 409, 5MB를 넘으면 413,
     * JPEG나 PNG가 아니면 400이다.
     */
    @PostMapping("/api/reviews/{id}/photos")
    @ResponseStatus(HttpStatus.CREATED)
    Created add(@PathVariable int id, HttpServletRequest request) throws IOException {
        int me = currentUser.get().getId();
        byte[] body = request.getInputStream().readNBytes(MAX_BYTES + 1);
        if (body.length > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "사진은 5MB까지다");
        }
        UUID file = storage.save(clean(body));
        try {
            return transaction.execute(status -> new Created(insert(id, me, file)));
        } catch (RuntimeException e) {
            storage.delete(file);
            throw e;
        }
    }

    private static byte[] clean(byte[] body) {
        try {
            return PhotoCleaner.toJpeg(body);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "올릴 수 없는 사진이다", e);
        }
    }

    private int insert(int reviewId, int me, UUID file) {
        // 리뷰를 잠근다. 여러 장을 한꺼번에 보내도 4장을 넘지 않고, 그사이 지운 리뷰에 붙지 않는다
        int placeId = jdbc.sql("""
                SELECT place_id FROM reviews WHERE id = ? AND user_id = ? AND deleted_at IS NULL FOR UPDATE
                """).params(reviewId, me).query(Integer.class).optional().orElseThrow(ReviewPhotoController::notFound);
        if (!places.findVisible(placeId).orElseThrow(ReviewPhotoController::notFound).isLocationOpen()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "리뷰를 받지 않는 장소다");
        }
        if (jdbc.sql("SELECT count(*) FROM review_photos WHERE review_id = ?").param(reviewId).query(Integer.class)
                .single() >= MAX) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "사진은 " + MAX + "장까지다");
        }
        return jdbc.sql("INSERT INTO review_photos (review_id, file) VALUES (?, ?) RETURNING id").params(reviewId, file)
                .query(Integer.class).single();
    }

    /**
     * 로그인하지 않아도 본다. 지운 리뷰, 숨긴 장소, 위치를 공개하지 않는 장소의 사진은 404다. 사진으로 위치가 드러날 수 있다 (docs/11).
     * 그사이 숨겼을 수 있으므로 브라우저는 저장해 둔 사진도 쓰기 전에 다시 묻는다.
     */
    @GetMapping("/api/photos/{id}")
    ResponseEntity<byte[]> get(@PathVariable int id) {
        Found photo = jdbc.sql("""
                SELECT r.place_id, p.file FROM review_photos p JOIN reviews r ON r.id = p.review_id
                WHERE p.id = ? AND r.deleted_at IS NULL
                """).param(id).query(Found.class).optional().orElseThrow(ReviewPhotoController::notFound);
        if (!places.findVisible(photo.placeId()).orElseThrow(ReviewPhotoController::notFound).isLocationOpen()) {
            throw notFound();
        }
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).cacheControl(CacheControl.noCache().cachePrivate())
                .eTag(photo.file().toString())
                .body(storage.read(photo.file()).orElseThrow(ReviewPhotoController::notFound));
    }

    /** 내 사진이 아니거나 리뷰를 지웠으면 404다. */
    @DeleteMapping("/api/photos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void delete(@PathVariable int id) {
        UUID file = jdbc.sql("""
                DELETE FROM review_photos p USING reviews r
                WHERE p.id = ? AND r.id = p.review_id AND r.user_id = ? AND r.deleted_at IS NULL RETURNING p.file
                """).params(id, currentUser.get().getId()).query(UUID.class).optional()
                .orElseThrow(ReviewPhotoController::notFound);
        storage.deleteAfterCommit(List.of(file));
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
