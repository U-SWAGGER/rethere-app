package com.rethere.global.access;

import java.util.Collection;

/**
 * 관리자의 접속 기록에 누구의 정보를 다뤘는지 더한다 (docs/22 6장). 누가, 언제, 어디서, 무엇을 했는지는 /api/admin 전체에서
 * 저절로 남으므로 부르지 않아도 된다.
 */
public interface AdminAccess {

    /**
     * 답에 나오거나 처리한 회원의 번호. null은 뺀다. <b>답을 보내기 전에 부른다.</b> 남기지 못하면 예외가 나서 정보도 나가지 않는다.
     * 읽기 전용 트랜잭션 안에서는 저장할 수 없다.
     */
    void members(Collection<Integer> ids);
}
