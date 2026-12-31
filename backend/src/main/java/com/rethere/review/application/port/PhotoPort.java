package com.rethere.review.application.port;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

/** 사진 파일. DB가 취소돼도 파일은 되돌아가지 않는다. */
public interface PhotoPort {

    /** 위치 정보를 지우고 저장한다. 사진이 아니거나 깨졌으면 틀린 값이다. @return 저장한 이름 */
    UUID save(byte[] original);

    Optional<byte[]> read(UUID file);

    void delete(UUID file);

    /** 지금 트랜잭션이 저장된 뒤에 지운다. 취소되면 지우지 않는다. */
    void deleteAfterCommit(Collection<UUID> files);
}
