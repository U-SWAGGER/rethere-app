package com.rethere.review.application.service;

import com.rethere.review.application.usecase.StatusCheckQueryUseCase;
import com.rethere.review.domain.repository.StatusCheckRepository;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 촬영지가 묻는 것만 따로 둔다. 리뷰를 쓰는 서비스에 두면 두 컨텍스트가 서로를 기다려 서버가 켜지지 않는다. */
@Service
class StatusCheckQueryService implements StatusCheckQueryUseCase {

    private final StatusCheckRepository checks;

    StatusCheckQueryService(StatusCheckRepository checks) {
        this.checks = checks;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<LocalDate> lastAppliedOn(int placeId) {
        return checks.lastAppliedOn(placeId);
    }
}
