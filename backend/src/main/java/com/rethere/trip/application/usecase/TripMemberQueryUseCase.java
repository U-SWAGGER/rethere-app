package com.rethere.trip.application.usecase;

import java.util.List;

/** 다른 컨텍스트가 여행의 일행을 묻는 문. 번호는 모두 일행 번호(trip_members)다. */
public interface TripMemberQueryUseCase {

    /** 지금 요청한 사람이 참여한 일행인가. 아니면 404다. @return 나의 일행 번호 */
    int requireMember(int tripId);

    /** 여행의 줄을 잠그고 권한을 다시 본다. 저장하기 전에, 다른 줄보다 먼저 부른다. READ_COMMITTED 트랜잭션 안이어야 한다 (docs/18). */
    int lockAsMember(int tripId);

    /** 이 여행에서 정산에 넣는 일행이면 저장이 끝날 때까지 줄을 잠근다. 그사이에 정산에서 빠지지 않는다. */
    boolean lockInSettlement(int tripId, int memberId);

    /** 정산 버전. 금액, 낸 사람, 정산 인원이 바뀔 때마다 DB가 올린다. */
    long settlementRevision(int tripId);

    /** 초대만 받은 사람과 나간 사람도 준다. 먼저 들어온 줄부터다. */
    List<TripMemberView> members(int tripId);

    /** @param inSettlement 지금 정산에 들어가는지. 초대만 받은 사람은 늘 거짓이다 */
    record TripMemberView(Integer id, String name, String status, boolean inSettlement) {
    }
}
