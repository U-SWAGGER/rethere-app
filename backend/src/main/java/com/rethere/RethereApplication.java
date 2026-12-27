package com.rethere;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

// 켤 때마다 임시 비밀번호를 만드는 기본 사용자를 끈다. 로그인은 카카오, 구글, 네이버로만 한다
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@EnableScheduling
public class RethereApplication {

    public static void main(String[] args) {
        SpringApplication.run(RethereApplication.class, args);
    }
}
