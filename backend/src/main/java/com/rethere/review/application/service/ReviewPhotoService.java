package com.rethere.review.application.service;

import com.rethere.global.domain.NotFoundException;
import com.rethere.review.application.port.MemberPort;
import com.rethere.review.application.port.PhotoPort;
import com.rethere.review.application.port.PlacePort;
import com.rethere.review.application.usecase.ReviewPhotoUseCase;
import com.rethere.review.domain.model.Review;
import com.rethere.review.domain.repository.ReviewPhotoRepository;
import com.rethere.review.domain.repository.ReviewPhotoRepository.Photo;
import com.rethere.review.domain.repository.ReviewRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
class ReviewPhotoService implements ReviewPhotoUseCase {

    private final ReviewRepository reviews;
    private final ReviewPhotoRepository photos;
    private final PlacePort places;
    private final MemberPort members;
    private final PhotoPort files;
    private final TransactionTemplate transaction;

    ReviewPhotoService(ReviewRepository reviews, ReviewPhotoRepository photos, PlacePort places, MemberPort members,
            PhotoPort files, TransactionTemplate transaction) {
        this.reviews = reviews;
        this.photos = photos;
        this.places = places;
        this.members = members;
        this.files = files;
        this.transaction = transaction;
    }

    /** 사진을 다듬고 저장하는 동안 리뷰를 잠가 두지 않는다. 파일을 먼저 두고, DB에 적지 못하면 파일을 지운다. */
    @Override
    public int add(int reviewId, byte[] original) {
        int me = members.requireMe();
        UUID file = files.save(original);
        try {
            return transaction.execute(status -> insert(reviewId, me, file));
        } catch (RuntimeException e) {
            files.delete(file);
            throw e;
        }
    }

    private int insert(int reviewId, int me, UUID file) {
        // 리뷰를 잠근다. 여러 장을 한꺼번에 보내도 4장을 넘지 않고, 그사이 지운 리뷰에 붙지 않는다
        Review review = reviews.findMineForUpdate(reviewId, me).orElseThrow(NotFoundException::new);
        places.findSpot(review.placeId()).orElseThrow(NotFoundException::new).requireReviewable();
        Review.requirePhotoRoom(photos.count(reviewId));
        return photos.add(reviewId, file);
    }

    @Override
    public PhotoView get(int id) {
        Photo photo = photos.find(id).orElseThrow(NotFoundException::new);
        if (!places.findLocationOpen(photo.placeId()).orElse(false)) {
            throw new NotFoundException();
        }
        return new PhotoView(photo.file(), files.read(photo.file()).orElseThrow(NotFoundException::new));
    }

    @Override
    @Transactional
    public void remove(int id) {
        UUID file = photos.removeMine(id, members.requireMe()).orElseThrow(NotFoundException::new);
        files.deleteAfterCommit(List.of(file));
    }
}
