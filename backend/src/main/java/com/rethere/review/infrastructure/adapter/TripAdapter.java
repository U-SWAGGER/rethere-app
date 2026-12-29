package com.rethere.review.infrastructure.adapter;

import com.rethere.review.application.port.TripPort;
import com.rethere.trip.application.usecase.TripMemberQueryUseCase;
import org.springframework.stereotype.Component;

/** 정산에도 같은 이름의 클래스가 있어서 빈의 이름을 따로 적는다. */
@Component("reviewTripAdapter")
class TripAdapter implements TripPort {

    private final TripMemberQueryUseCase trips;

    TripAdapter(TripMemberQueryUseCase trips) {
        this.trips = trips;
    }

    @Override
    public void requireMember(int tripId) {
        trips.requireMember(tripId);
    }
}
