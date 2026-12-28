package com.rethere.settlement.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rethere.settlement.domain.model.Settlement.Expense;
import com.rethere.settlement.domain.model.Settlement.Transfer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Spring과 DB 없이 계산만 본다. */
class SettlementTest {

    private static final int A = 1;
    private static final int B = 2;
    private static final int C = 3;
    private static final int D = 4;

    @Test
    void 문서의_예와_같다() {
        int 주희 = 1;
        int 현우 = 2;
        int 수빈 = 3;
        int 민지 = 4;
        var result = Settlement.of(Set.of(주희, 현우, 수빈, 민지),
                List.of(new Expense(144_000, 주희), new Expense(36_000, 현우), new Expense(60_000, 민지)));

        assertThat(result).isEqualTo(new Settlement(240_000, 4, 60_000, 0,
                List.of(new Transfer(현우, 주희, 24_000), new Transfer(수빈, 주희, 60_000))));
    }

    @Test
    void 남는_원은_그_지출을_낸_사람이_낸다() {
        assertThat(Settlement.of(Set.of(A, B, C), List.of(new Expense(100, A))).transfers())
                .containsExactly(new Transfer(B, A, 33), new Transfer(C, A, 33));

        // 지출마다 나누므로 한 사람당 100원이어도 99원을 보낸다
        var three = Settlement.of(Set.of(A, B, C),
                List.of(new Expense(100, A), new Expense(100, A), new Expense(100, A)));
        assertThat(three.perPerson()).isEqualTo(100);
        assertThat(three.transfers()).containsExactly(new Transfer(B, A, 99), new Transfer(C, A, 99));

        // 인원보다 적은 금액은 낸 사람이 모두 낸다
        assertThat(Settlement.of(Set.of(A, B, C, D), List.of(new Expense(3, A))))
                .isEqualTo(new Settlement(3, 4, 0, 0, List.of()));
    }

    @Test
    void 낸_총액이_같아도_남는_원_때문에_보낼_수_있다() {
        var result = Settlement.of(Set.of(A, B), List.of(new Expense(2, A), new Expense(1, B), new Expense(1, B)));

        assertThat(result).isEqualTo(new Settlement(4, 2, 2, 0, List.of(new Transfer(B, A, 1))));
    }

    @Test
    void 낸_사람이_하나라도_비어_있으면_보낼_돈을_계산하지_않는다() {
        var result = Settlement.of(Set.of(A, B, C),
                List.of(new Expense(100, A), new Expense(50, null), new Expense(60, null)));

        assertThat(result).isEqualTo(new Settlement(210, 3, 70, 2, List.of()));
    }

    @Test
    void 받은_일행을_모두_똑같이_세고_받지_않은_사람은_없다() {
        // 이름만 있거나 나간 사람도 번호가 있다. 아무것도 내지 않은 C와 D도 나눈다
        var all = Settlement.of(Set.of(A, B, C, D), List.of(new Expense(400, A)));
        assertThat(all.memberCount()).isEqualTo(4);
        assertThat(all.transfers()).containsExactly(
                new Transfer(B, A, 100), new Transfer(C, A, 100), new Transfer(D, A, 100));

        var withoutD = Settlement.of(Set.of(A, B, C), List.of(new Expense(400, A)));
        assertThat(withoutD.memberCount()).isEqualTo(3);
        assertThat(withoutD.transfers()).containsExactly(new Transfer(B, A, 133), new Transfer(C, A, 133));
    }

    @Test
    void 지출이_없거나_혼자면_보낼_돈이_없다() {
        assertThat(Settlement.of(Set.of(A, B), List.of())).isEqualTo(new Settlement(0, 2, 0, 0, List.of()));
        assertThat(Settlement.of(Set.of(A), List.of(new Expense(777, A))))
                .isEqualTo(new Settlement(777, 1, 777, 0, List.of()));
    }

    @Test
    void 많이_보낼_사람과_많이_받을_사람부터_잇는다() {
        // A +30, B +50, C -30, D -50. 번호 순서로 이으면 세 번을 보내야 한다
        var result = Settlement.of(Set.of(A, B, C, D),
                List.of(new Expense(80, A), new Expense(100, B), new Expense(20, C)));

        assertThat(result.transfers()).containsExactly(new Transfer(C, A, 30), new Transfer(D, B, 50));
    }

    @Test
    void 금액이_같으면_번호가_작은_사람부터_잇는다() {
        // A와 B는 +20씩, C와 D는 -20씩이다. 번호는 일부러 뒤집어 넣는다
        var members = new LinkedHashSet<>(List.of(D, C, B, A));
        var result = Settlement.of(members, List.of(new Expense(40, B), new Expense(40, A)));

        assertThat(result.transfers()).containsExactly(new Transfer(C, A, 20), new Transfer(D, B, 20));
    }

    @Test
    void 잘못된_입력은_거절한다() {
        assertThatThrownBy(() -> Settlement.of(Set.of(), List.of())).isInstanceOf(IllegalArgumentException.class);

        int notMember = 9;
        var missing = new Expense(100, null);
        for (Expense wrong : List.of(new Expense(0, A), new Expense(-1, A), new Expense(0, null),
                new Expense(100, notMember))) {
            // 낸 사람이 비어 있는 지출이 앞뒤에 있어도 놓치지 않는다
            for (var expenses : List.of(List.of(wrong), List.of(missing, wrong), List.of(wrong, missing))) {
                assertThatThrownBy(() -> Settlement.of(Set.of(A, B), expenses))
                        .as("%s", expenses).isInstanceOf(IllegalArgumentException.class);
            }
        }
    }

    @Test
    void 낸_사람_말고는_null을_받지_않는다() {
        // 낸 사람이 비어 있어 보낼 돈을 계산하지 않을 때도 확인한다
        var missing = List.of(new Expense(100, null));
        assertThatThrownBy(() -> Settlement.of(null, missing)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Settlement.of(Set.of(A), null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Settlement.of(new HashSet<>(Arrays.asList(A, null)), missing))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Settlement.of(Set.of(A), Arrays.asList(new Expense(100, null), null)))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void 아주_큰_금액도_맞고_총액이_long을_넘으면_거절한다() {
        long max = Long.MAX_VALUE;
        var result = Settlement.of(Set.of(A, B, C), List.of(new Expense(max - 1, A), new Expense(1, B)));
        assertThat(result).isEqualTo(new Settlement(max, 3, max / 3, 0,
                List.of(new Transfer(B, A, (max - 1) / 3), new Transfer(C, A, (max - 1) / 3))));

        assertThatThrownBy(() -> Settlement.of(Set.of(A, B), List.of(new Expense(max, A), new Expense(1, B))))
                .isInstanceOf(ArithmeticException.class);
        assertThatThrownBy(() -> Settlement.of(Set.of(A, B), List.of(new Expense(max, null), new Expense(1, B))))
                .isInstanceOf(ArithmeticException.class);
    }

    @Test
    void 결과의_목록은_바꿀_수_없다() {
        var transfers = Settlement.of(Set.of(A, B), List.of(new Expense(100, A))).transfers();
        assertThatThrownBy(() -> transfers.add(new Transfer(A, B, 1)))
                .isInstanceOf(UnsupportedOperationException.class);

        var mine = new ArrayList<>(List.of(new Transfer(B, A, 50)));
        var result = new Settlement(100, 2, 50, 0, mine);
        mine.clear();
        assertThat(result.transfers()).hasSize(1);
    }

    @Test
    void 무엇을_넣어도_돈이_맞고_순서를_섞어도_같다() {
        var random = new Random(45);
        for (int round = 0; round < 2_000; round++) {
            var members = new ArrayList<Integer>();
            for (int id = 0, count = 1 + random.nextInt(8); members.size() < count;) {
                members.add(id += 1 + random.nextInt(5));
            }
            var expenses = new ArrayList<Expense>();
            for (int i = random.nextInt(12); i > 0; i--) {
                // 작은 금액은 남는 원이 자주 생긴다
                long amount = 1 + random.nextInt(random.nextBoolean() ? 20 : 1_000_000);
                expenses.add(new Expense(amount, members.get(random.nextInt(members.size()))));
            }

            var result = Settlement.of(new LinkedHashSet<>(members), expenses);

            long total = expenses.stream().mapToLong(Expense::amount).sum();
            long spentByAll = 0;
            for (int id : members) {
                long paid = 0;
                long shouldSpend = 0;
                for (Expense expense : expenses) {
                    long share = expense.amount() / members.size();
                    boolean payer = expense.payerId() == id;
                    paid += payer ? expense.amount() : 0;
                    shouldSpend += payer ? expense.amount() - share * (members.size() - 1) : share;
                }
                long sent = result.transfers().stream().filter(t -> t.fromId() == id).mapToLong(Transfer::amount).sum();
                long got = result.transfers().stream().filter(t -> t.toId() == id).mapToLong(Transfer::amount).sum();
                assertThat(paid + sent - got).as("%d번째, 일행 %d", round, id).isEqualTo(shouldSpend);
                assertThat(sent == 0 || got == 0).as("보내기도 하고 받기도 하는 사람은 없다").isTrue();
                spentByAll += paid + sent - got;
            }
            assertThat(spentByAll).isEqualTo(total).isEqualTo(result.total());
            assertThat(result.transfers()).hasSizeLessThan(members.size())
                    .allMatch(t -> t.amount() > 0 && t.fromId() != t.toId());

            Collections.shuffle(members, random);
            Collections.shuffle(expenses, random);
            assertThat(Settlement.of(new LinkedHashSet<>(members), expenses)).isEqualTo(result);
        }
    }
}
