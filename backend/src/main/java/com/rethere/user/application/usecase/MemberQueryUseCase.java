package com.rethere.user.application.usecase;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/** 다른 컨텍스트가 회원을 묻는 문. 번호는 모두 사용자 번호(users)다. */
public interface MemberQueryUseCase {

    /** 지금 요청한 사람. 로그인하지 않았거나 정지됐거나 탈퇴했으면 401이 된다. */
    int requireMe();

    /** 누구나 부르는 API에서 쓴다. 로그인하지 않았으면 비어 있다. */
    Optional<Integer> findMe();

    /** 없는 번호는 빠진다. */
    Map<Integer, String> nicknames(Collection<Integer> ids);

    /** 이 사람의 일을 차례로 하게 저장이 끝날 때까지 줄을 잠근다. 세는 것은 다음 문장에서 해야 한다. */
    void lock(int id);
}
