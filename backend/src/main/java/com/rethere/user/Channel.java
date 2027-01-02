package com.rethere.user;

import java.util.Arrays;

/** 우리가 링크에 붙인 꼬리표(#266). 여기에 없는 이름은 저장하지 않는다. frontend/src/shared/config/channels.ts와 같아야 한다. */
enum Channel {
    THREADS, INSTA, STORY, CAFE, FRIEND;

    /** 꼬리표가 없는 방문. */
    static final String NONE = "NONE";
    /** 동의하지 않았거나 꼬리표가 없는 가입. */
    static final String UNKNOWN = "UNKNOWN";

    /** 가입을 막지 않으려고, 모르는 이름이면 오류를 내지 않고 모름으로 센다. */
    static String ofSignup(boolean agreed, String name) {
        return agreed && Arrays.stream(values()).anyMatch(c -> c.name().equals(name)) ? name : UNKNOWN;
    }
}
