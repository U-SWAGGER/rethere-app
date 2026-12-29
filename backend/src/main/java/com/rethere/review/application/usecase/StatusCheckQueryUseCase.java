package com.rethere.review.application.usecase;

import java.time.LocalDate;
import java.util.Optional;

public interface StatusCheckQueryUseCase {

    /** 반영한 확인 기록 가운데 가장 최근의 방문 날짜. 촬영지가 묻는다. 장소의 줄을 잠근 다음에 물어야 방금 저장된 기록을 놓치지 않는다. */
    Optional<LocalDate> lastAppliedOn(int placeId);
}
