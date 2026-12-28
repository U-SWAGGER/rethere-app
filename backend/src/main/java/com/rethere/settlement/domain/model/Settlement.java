package com.rethere.settlement.domain.model;

import com.rethere.global.domain.DomainRuleViolationException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * 여행에서 쓴 돈을 똑같이 나눠 누가 누구에게 얼마를 보낼지 계산한다 (docs/02 "나누기", "정산"). 저장하지 않고 볼 때마다 계산한다.
 *
 * <p>지출마다 나누고, 나누어떨어지지 않아 남는 원은 그 지출을 낸 사람이 낸다.
 *
 * <p>결과는 {@link #ofTrip}이나 {@link #of}로만 얻는다. 생성자는 값이 맞는지 확인하지 않는다.
 *
 * @param perPerson 총액을 인원으로 나눈 참고 금액. 남는 원 때문에 실제로 부담하는 금액과 몇 원 다를 수 있다
 * @param missingPayers 낸 사람을 적지 않은 지출의 수. 0이 아니면 보낼 돈을 계산하지 않은 것이라 transfers가 비어 있다
 * @param transfers 보낼 사람, 받을 사람의 번호 순서다
 */
public record Settlement(long total, int memberCount, long perPerson, int missingPayers, List<Transfer> transfers) {

    /**
     * @param amount 원. 1 이상이다
     * @param payerId 낸 사람의 일행 번호(trip_members). 적지 않았으면 null
     */
    public record Expense(long amount, Integer payerId) {
    }

    /** 두 번호 모두 일행 번호(trip_members)다. 사용자 번호가 아니다. */
    public record Transfer(int fromId, int toId, long amount) {
    }

    public Settlement {
        transfers = List.copyOf(transfers);
    }

    /**
     * 여행의 정산. 저장된 값이 나눌 수 없는 상태면 까닭을 알린다. 사람을 몰래 더하면 모두의 금액이 바뀌므로 계산하지 않는다.
     *
     * @throws DomainRuleViolationException 지출이 있는데 일행이 없거나, 낸 사람이 memberIds에 없으면
     */
    public static Settlement ofTrip(Set<Integer> memberIds, List<Expense> expenses) {
        if (memberIds.isEmpty()) {
            if (expenses.isEmpty()) {
                return new Settlement(0, 0, 0, 0, List.of());
            }
            throw new DomainRuleViolationException("정산에 넣는 일행이 없어 나눌 수 없다");
        }
        if (!expenses.stream().map(Expense::payerId).filter(Objects::nonNull).allMatch(memberIds::contains)) {
            throw new DomainRuleViolationException("정산에 넣지 않는 일행이 낸 지출이 있다. 낸 사람을 고쳐야 한다");
        }
        return of(memberIds, expenses);
    }

    /**
     * 넣는 순서가 달라도 결과가 같다.
     *
     * @param memberIds 정산에 넣을 일행의 번호(trip_members). 누구를 넣을지는 부르는 쪽이 정한다
     * @throws IllegalArgumentException 일행이 없거나, 금액이 1원보다 작거나, 낸 사람이 memberIds에 없으면
     * @throws ArithmeticException 총액이 long을 넘으면
     * @throws NullPointerException 목록이나 그 안의 일행 번호, 지출이 null이면. null이어도 되는 것은 payerId뿐이다
     */
    public static Settlement of(Set<Integer> memberIds, List<Expense> expenses) {
        memberIds = Set.copyOf(memberIds);
        if (memberIds.isEmpty()) {
            throw new IllegalArgumentException("정산할 일행이 없다");
        }
        long total = 0;
        int missingPayers = 0;
        for (Expense expense : expenses) {
            if (expense.amount() < 1) {
                throw new IllegalArgumentException("금액이 1원보다 작다");
            }
            if (expense.payerId() == null) {
                missingPayers++;
            } else if (!memberIds.contains(expense.payerId())) {
                throw new IllegalArgumentException("낸 사람이 정산할 일행에 없다");
            }
            total = Math.addExact(total, expense.amount());
        }
        int count = memberIds.size();
        return new Settlement(total, count, total / count, missingPayers,
                missingPayers > 0 ? List.of() : transfers(balances(memberIds, expenses)));
    }

    /** 사람마다 받을 돈(+)이나 보낼 돈(-). 모두 더하면 0이고, 누구도 총액을 넘지 않는다. */
    private static TreeMap<Integer, Long> balances(Set<Integer> memberIds, List<Expense> expenses) {
        int count = memberIds.size();
        long owes = expenses.stream().mapToLong(expense -> expense.amount() / count).sum();
        var balances = new TreeMap<Integer, Long>();
        for (Integer id : memberIds) {
            balances.put(id, -owes);
        }
        for (Expense expense : expenses) {
            balances.merge(expense.payerId(), expense.amount() / count * count, Long::sum);
        }
        return balances;
    }

    /** 가장 많이 보낼 사람이 가장 많이 받을 사람에게 보낸다. 한 번에 한 사람은 끝나므로 많아야 인원보다 하나 적다. */
    private static List<Transfer> transfers(TreeMap<Integer, Long> balances) {
        var transfers = new ArrayList<Transfer>();
        while (true) {
            int from = balances.firstKey();
            int to = from;
            // 번호 순서로 보므로 금액이 같으면 번호가 작은 사람이다
            for (var balance : balances.entrySet()) {
                if (balance.getValue() < balances.get(from)) {
                    from = balance.getKey();
                }
                if (balance.getValue() > balances.get(to)) {
                    to = balance.getKey();
                }
            }
            long amount = Math.min(-balances.get(from), balances.get(to));
            if (amount == 0) {
                break;
            }
            balances.merge(from, amount, Long::sum);
            balances.merge(to, -amount, Long::sum);
            transfers.add(new Transfer(from, to, amount));
        }
        transfers.sort(Comparator.comparingInt(Transfer::fromId).thenComparingInt(Transfer::toId));
        return transfers;
    }
}
