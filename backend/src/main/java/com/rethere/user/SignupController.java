package com.rethere.user;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class SignupController {

    static final int NICKNAME_MAX = 12;

    // 헷갈리는 0, O, 1, I를 뺀 32자. 친구 코드는 여덟 자리면 약 1조 가지라 추측하기 어렵다
    private static final String CODE_LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int FRIEND_CODE_LENGTH = 8;
    /** 닉네임이 같은 사람을 구분하는 태그. 남에게도 보이므로 친구 코드와 따로 만든다. */
    private static final int TAG_LENGTH = 6;

    private final SecureRandom random = new SecureRandom();
    private final CurrentUser currentUser;
    private final UserRepository users;

    SignupController(CurrentUser currentUser, UserRepository users) {
        this.currentUser = currentUser;
        this.users = users;
    }

    /** usage는 이용 기록 분석(선택)이고 없으면 동의하지 않은 것이다. channel은 들어온 채널이고 usage가 참일 때만 쓴다. */
    record Signup(String nickname, boolean ageOver14, boolean terms, boolean privacy, Boolean usage, String channel) {
    }

    @PostMapping("/api/signup")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void signup(@RequestBody Signup request) {
        String nickname = cleanNickname(request.nickname());
        if (!request.ageOver14() || !request.terms() || !request.privacy()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "세 가지에 모두 동의해야 한다");
        }
        Integer id = currentUser.get().getId();
        Instant now = Instant.now();
        String friendCode = newCode(FRIEND_CODE_LENGTH, users::existsByFriendCode);
        String tag = newCode(TAG_LENGTH, users::existsByTag);
        if (users.join(id, nickname, friendCode, tag, now) == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 가입했다");
        }
        users.saveConsents(id, now);
        boolean usage = Boolean.TRUE.equals(request.usage());
        if (usage) {
            users.saveUsageConsent(id, now);
        }
        // 회원과 잇지 않고 그 주의 합계에만 더한다 (#266)
        users.countSignup(Channel.ofSignup(usage, request.channel()));
    }

    /** 앞뒤 공백을 뺀 이름. 보이는 글자가 없거나, 줄바꿈 같은 제어 문자가 있거나, 12자를 넘으면 400이다. */
    static String cleanNickname(String input) {
        String name = input == null ? "" : input.replaceAll("^[\\s\\p{Z}]+|[\\s\\p{Z}]+$", "");
        // 폭이 없는 글자(\p{Cf})만 있으면 화면에 빈 이름으로 보인다
        if (name.matches("[\\s\\p{Z}\\p{Cf}]*") || name.matches("(?s).*\\p{Cc}.*") || name.length() > NICKNAME_MAX) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "이름은 1자부터 12자까지다");
        }
        return name;
    }

    /** 다른 회원과 겹치면 다시 만든다. */
    private String newCode(int length, Predicate<String> taken) {
        String code;
        do {
            code = random.ints(length, 0, CODE_LETTERS.length())
                    .mapToObj(i -> CODE_LETTERS.substring(i, i + 1)).collect(Collectors.joining());
        } while (taken.test(code));
        return code;
    }
}
