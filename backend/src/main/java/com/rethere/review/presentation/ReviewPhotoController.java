package com.rethere.review.presentation;

import com.rethere.review.application.usecase.ReviewPhotoUseCase;
import com.rethere.review.application.usecase.ReviewPhotoUseCase.PhotoView;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 리뷰 사진 올리기, 보기, 지우기. */
@RestController
class ReviewPhotoController {

    private final ReviewPhotoUseCase photos;

    ReviewPhotoController(ReviewPhotoUseCase photos) {
        this.photos = photos;
    }

    record Created(int id) {
    }

    /**
     * 본문에 사진 파일 하나를 그대로 보낸다. 폼(multipart)으로 받으면 위치가 든 원본이 서버의 임시 폴더에 남을 수 있다.
     *
     * <p>내 리뷰가 아니거나 지웠으면 404, 위치를 공개하지 않는 장소이거나 이미 4장이면 409, 5MB를 넘으면 413,
     * JPEG나 PNG가 아니면 400이다.
     */
    @PostMapping("/api/reviews/{id}/photos")
    @ResponseStatus(HttpStatus.CREATED)
    Created add(@PathVariable int id, InputStream body) throws IOException {
        // 넘는지만 알면 되므로 한 바이트만 더 읽는다
        byte[] photo = body.readNBytes(ReviewPhotoUseCase.MAX_BYTES + 1);
        if (photo.length > ReviewPhotoUseCase.MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "사진은 5MB까지다");
        }
        return new Created(photos.add(id, photo));
    }

    /** 로그인하지 않아도 본다. 그사이 숨겼을 수 있으므로 브라우저는 저장해 둔 사진도 쓰기 전에 다시 묻는다. */
    @GetMapping("/api/photos/{id}")
    ResponseEntity<byte[]> get(@PathVariable int id) {
        PhotoView photo = photos.get(id);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).cacheControl(CacheControl.noCache().cachePrivate())
                .eTag(photo.file().toString()).body(photo.jpeg());
    }

    /** 내 사진이 아니거나 리뷰를 지웠으면 404다. */
    @DeleteMapping("/api/photos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable int id) {
        photos.remove(id);
    }
}
