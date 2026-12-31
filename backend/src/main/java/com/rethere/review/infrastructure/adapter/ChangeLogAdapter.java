package com.rethere.review.infrastructure.adapter;

import com.rethere.place.application.usecase.ChangeLogCommandUseCase;
import com.rethere.review.application.port.ChangeLogPort;
import org.springframework.stereotype.Component;

@Component
class ChangeLogAdapter implements ChangeLogPort {

    private final ChangeLogCommandUseCase changes;

    ChangeLogAdapter(ChangeLogCommandUseCase changes) {
        this.changes = changes;
    }

    @Override
    public void reviewDeleted(int reviewId, int adminId) {
        changes.recordReviewDeleted(reviewId, adminId);
    }
}
