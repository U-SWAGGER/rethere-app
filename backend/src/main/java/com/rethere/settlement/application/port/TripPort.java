package com.rethere.settlement.application.port;

import java.util.List;

/** 정산이 여행에 바라는 것. 번호는 모두 일행 번호(trip_members)다. */
public interface TripPort {

    /** 참여한 일행만 통과한다. @return 나의 일행 번호 */
    int requireMember(int tripId);

    /** 여행을 잠그고 권한을 다시 본다. 저장할 때는 이것을 가장 먼저 부른다 (docs/18). @return 나의 일행 번호 */
    int lockAsMember(int tripId);

    /** 낸 사람이 될 수 있는가. 될 수 있으면 저장할 때까지 정산에서 빠지지 않게 잠근다. */
    boolean lockPayer(int tripId, int memberId);

    long revision(int tripId);

    /** 정산에서 빠진 사람도 준다. 먼저 들어온 사람부터다. */
    List<TripMember> members(int tripId);

    record TripMember(Integer id, String name, String status, boolean inSettlement) {
    }
}
