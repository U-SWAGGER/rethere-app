package com.rethere.review.infrastructure.adapter;

import com.rethere.review.application.port.MemberPort;
import com.rethere.user.application.usecase.MemberQueryUseCase;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
class MemberAdapter implements MemberPort {

    private final MemberQueryUseCase members;

    MemberAdapter(MemberQueryUseCase members) {
        this.members = members;
    }

    @Override
    public int requireMe() {
        return members.requireMe();
    }

    @Override
    public Optional<Integer> findMe() {
        return members.findMe();
    }

    @Override
    public Map<Integer, String> nicknames(Collection<Integer> ids) {
        return members.nicknames(ids);
    }

    @Override
    public void lock(int id) {
        members.lock(id);
    }
}
