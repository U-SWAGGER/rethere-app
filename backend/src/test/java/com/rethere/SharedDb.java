package com.rethere;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * 시험들이 함께 쓰는 DB. {@code @Import(SharedDb.class)}를 붙인 클래스는 설정이 같으면 DB와 서버를 다시 켜지 않는다.
 * 앞 시험이 넣은 값이 남지 않도록, 클래스에 {@code @Transactional}이 있고 모두 되돌리는 시험만 쓴다.
 * {@code NOT_SUPPORTED}처럼 정말 저장하는 시험이 하나라도 있으면 {@link CopiedDb}를 쓴다.
 * 되돌려도 번호(id)는 이어지므로 {@code id = 1}처럼 적지 않는다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class SharedDb {

    @Bean
    @ServiceConnection
    PostgreSQLContainer db() {
        return new PostgreSQLContainer("postgres:18-alpine");
    }
}
