package com.rethere.review.application.usecase;

import com.rethere.review.application.command.ChangeReviewCommand;
import com.rethere.review.application.command.WriteReviewCommand;

/** 리뷰를 쓰고 고치고 지운다. 고치고 지우는 것은 쓴 사람만 한다. */
public interface ReviewCommandUseCase {

    /** @return 새 리뷰의 번호 */
    int write(WriteReviewCommand command);

    void change(ChangeReviewCommand command);

    /** 바로 안 보이고 30일 뒤에 완전히 지운다. 확인 기록과 마지막 확인일은 남는다 (docs/04 규칙 2). */
    void remove(int id);

    /** 지운 지 days일이 지난 리뷰와 사진을 완전히 없앤다. 권한은 보지 않으므로 서버가 때맞춰 부른다. @return 없앤 리뷰의 수 */
    int purge(int days);
}
