package com.rethere.settlement.infrastructure.adapter;

import com.rethere.settlement.application.port.TripPort;
import com.rethere.trip.application.usecase.TripMemberQueryUseCase;
import java.util.List;
import org.springframework.stereotype.Component;

/** 여행의 문을 부르고 정산의 말로 바꾼다. */
@Component
class TripAdapter implements TripPort {

    private final TripMemberQueryUseCase trips;

    TripAdapter(TripMemberQueryUseCase trips) {
        this.trips = trips;
    }

    @Override
    public int requireMember(int tripId) {
        return trips.requireMember(tripId);
    }

    @Override
    public int lockAsMember(int tripId) {
        return trips.lockAsMember(tripId);
    }

    @Override
    public boolean lockPayer(int tripId, int memberId) {
        return trips.lockInSettlement(tripId, memberId);
    }

    @Override
    public long revision(int tripId) {
        return trips.settlementRevision(tripId);
    }

    @Override
    public List<TripMember> members(int tripId) {
        return trips.members(tripId).stream()
                .map(m -> new TripMember(m.id(), m.name(), m.status(), m.inSettlement())).toList();
    }
}
