package com.rethere.review.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rethere.global.domain.DomainRuleViolationException;
import com.rethere.global.domain.InvalidValueException;
import com.rethere.global.domain.LimitExceededException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 리뷰의 규칙. DB와 Spring 없이 본다. 값마다의 오류 문구는 ReviewContractTest가 본다. */
class ReviewRulesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 5, 1);
    private static final Instant NOW = Instant.parse("2026-05-02T00:00:00Z");

    @Test
    void 방문_날짜는_받은_오늘까지다() {
        assertThat(input(Map.of("visitedOn", "2026-05-01")).visitedOn()).isEqualTo(TODAY);
        assertThatThrownBy(() -> input(Map.of("visitedOn", "2026-05-02"))).isInstanceOf(InvalidValueException.class);
        assertThatThrownBy(() -> input(Map.of("visitedOn", "1899-12-31"))).isInstanceOf(InvalidValueException.class);
    }

    @Test
    void 고칠_때_다시_고를_수_없는_작품은_남기고_안_봤다고_하면_모두_뺀다() {
        Review review = Review.write(1, 2, null, input(Map.of("workIds", List.of(10, 11))));

        review.change(input(Map.of("workIds", List.of(12))), Set.of(11, 12), NOW);
        assertThat(review.workIds()).containsExactlyInAnyOrder(10, 12);
        assertThat(review.updatedAt()).isEqualTo(NOW);

        review.change(input(Map.of("workIds", List.of(), "noWork", true)), Set.of(11, 12), NOW);
        assertThat(review.workIds()).isEmpty();
    }

    @Test
    void 그대로예요만_바로_반영한다() {
        assertThat(StatusCheck.write(1, 2, input(Map.of())).applied()).isTrue();
        assertThat(StatusCheck.write(1, 2, input(Map.of("status", "GONE"))).applied()).isFalse();
    }

    @Test
    void 날짜나_응답이_그대로면_관리자가_확인한_결과를_두고_달라지면_다시_본다() {
        StatusCheck same = handled("OTHER", "지어낸 한 줄");
        same.change(input(Map.of("status", "OTHER", "statusNote", "지어낸 한 줄", "content", "글만 고침")));
        assertThat(same.applied()).isTrue();
        assertThat(same.handled()).isTrue();

        for (Map<String, Object> change : List.<Map<String, Object>>of(
                Map.of("status", "OTHER", "statusNote", "다른 한 줄"), Map.of("status", "GONE"),
                Map.of("status", "OTHER", "statusNote", "지어낸 한 줄", "visitedOn", "2026-04-01"))) {
            StatusCheck check = handled("OTHER", "지어낸 한 줄");
            check.change(input(change));
            assertThat(check.applied()).isFalse();
            assertThat(check.handled()).isFalse();
        }
    }

    @Test
    void 위치를_공개하지_않는_곳은_작품보다_먼저_막는다() {
        var closed = new Spot(1, false, Set.of());
        assertThatThrownBy(closed::requireReviewable).isInstanceOf(DomainRuleViolationException.class);
        assertThatThrownBy(closed::requireFixable).isInstanceOf(DomainRuleViolationException.class);
        assertThatThrownBy(() -> new Spot(1, true, Set.of(10)).requireWorks(Set.of(10, 11)))
                .isInstanceOf(InvalidValueException.class);
    }

    @Test
    void 사진은_네_장_신고는_하루_열_건까지다() {
        assertThatCode(() -> Review.requirePhotoRoom(3)).doesNotThrowAnyException();
        assertThatThrownBy(() -> Review.requirePhotoRoom(4)).isInstanceOf(DomainRuleViolationException.class);
        assertThatCode(() -> Report.requireRoom(9)).doesNotThrowAnyException();
        assertThatThrownBy(() -> Report.requireRoom(10)).isInstanceOf(LimitExceededException.class);
    }

    private static StatusCheck handled(String answer, String note) {
        return StatusCheck.restore(1, 1, 2, TODAY, answer, note, true, true);
    }

    /** 맞는 값에 changes를 덮어쓴다. */
    private static ReviewInput input(Map<String, Object> changes) {
        var values = new HashMap<String, Object>(
                Map.of("visitedOn", "2026-05-01", "rating", 4, "status", "SAME", "workIds", List.of(10)));
        values.putAll(changes);
        return ReviewInput.read(values, TODAY);
    }
}
