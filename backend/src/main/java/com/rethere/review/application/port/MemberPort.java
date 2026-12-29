package com.rethere.review.application.port;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/** 리뷰가 회원에 바라는 것. 번호는 모두 사용자 번호다. */
public interface MemberPort {

    int requireMe();

    /** 로그인하지 않았으면 비어 있다. */
    Optional<Integer> findMe();

    Map<Integer, String> nicknames(Collection<Integer> ids);

    /** 한 사람이 한꺼번에 여러 번 보내도 차례로 하게 한다. 세는 것은 다음 문장에서 한다. */
    void lock(int id);
}
