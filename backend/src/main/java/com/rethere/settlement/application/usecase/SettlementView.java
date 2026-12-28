package com.rethere.settlement.application.usecase;

import java.util.List;

/**
 * @param revision 정산 버전. 지출 목록의 버전과 같아야 같은 때의 것이다
 * @param perPerson 참고 금액. 남는 원은 그 지출을 낸 사람이 내서, 실제로 부담하는 금액과 몇 원 다를 수 있다
 * @param missingPayers 0이 아니면 보낼 돈을 계산하지 않은 것이다. 0인데 transfers가 비어 있으면 보낼 돈이 없는 것이다
 * @param me 나의 일행 번호. 정산에서 빠졌으면 members에 없다
 */
public record SettlementView(long revision, long total, int memberCount, long perPerson, int missingPayers, int me,
        List<Member> members, List<Transfer> transfers) {

    /** 정산에 넣는 일행. id는 일행 번호(trip_members)다. */
    public record Member(Integer id, String name, String status) {
    }

    /** 두 번호 모두 일행 번호(trip_members)다. */
    public record Transfer(int fromId, int toId, long amount) {
    }
}
