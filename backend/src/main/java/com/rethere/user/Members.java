package com.rethere.user;

import com.rethere.user.application.usecase.MemberQueryUseCase;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** 다른 컨텍스트에 여는 문. 회원을 4계층으로 옮길 때(#160) SQL은 infrastructure로 간다. */
@Component
class Members implements MemberQueryUseCase {

    private final CurrentUser currentUser;
    private final JdbcClient jdbc;

    Members(CurrentUser currentUser, JdbcClient jdbc) {
        this.currentUser = currentUser;
        this.jdbc = jdbc;
    }

    @Override
    public int requireMe() {
        return currentUser.get().getId();
    }

    @Override
    public Optional<Integer> findMe() {
        return currentUser.find().map(User::getId);
    }

    @Override
    public Map<Integer, String> nicknames(Collection<Integer> ids) {
        var names = new HashMap<Integer, String>();
        jdbc.sql("SELECT id, nickname FROM users WHERE id = ANY (:ids)").param("ids", ids.toArray(Integer[]::new))
                .query(row -> {
                    names.put(row.getInt("id"), row.getString("nickname"));
                });
        return names;
    }

    @Override
    public void lock(int id) {
        jdbc.sql("SELECT id FROM users WHERE id = ? FOR NO KEY UPDATE").param(id).query(Integer.class).optional();
    }
}
