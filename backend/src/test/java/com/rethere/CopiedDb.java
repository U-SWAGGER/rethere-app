package com.rethere;

import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicInteger;
import org.flywaydb.core.Flyway;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * 시험 클래스가 혼자 쓰는 DB. PostgreSQL은 한 번만 켜고, 표를 만들어 둔 DB를 클래스마다 복사한다.
 * 클래스마다 DB가 달라서 정말 저장해도 다른 시험과 섞이지 않는다. 모두 되돌리는 시험은 {@link SharedDb}가 더 빠르다.
 */
public class CopiedDb extends PostgreSQLContainer {

    private static final String IMAGE = "postgres:18-alpine";
    private static final AtomicInteger COUNT = new AtomicInteger();
    private static PostgreSQLContainer server;

    private boolean copied;

    public CopiedDb() {
        super(IMAGE);
    }

    /** 시험이 모두 끝나면 Testcontainers가 지운다. 켜 둔 Spring이 연결을 10개씩 잡고 있어서 연결 수를 늘린다. */
    private static synchronized PostgreSQLContainer server() {
        if (server == null) {
            PostgreSQLContainer started = new PostgreSQLContainer(IMAGE);
            started.setCommand("postgres", "-c", "fsync=off", "-c", "max_connections=500");
            started.start();
            Flyway.configure().dataSource(started.getJdbcUrl(), started.getUsername(), started.getPassword()).load()
                    .migrate();
            server = started;
        }
        return server;
    }

    @Override
    public void start() {
        if (copied) {
            return;
        }
        String name = "copy" + COUNT.incrementAndGet();
        try (var connection = server().createConnection(""); var statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE " + name + " TEMPLATE " + server().getDatabaseName());
        } catch (SQLException e) {
            throw new IllegalStateException("시험용 DB를 복사하지 못했다", e);
        }
        withDatabaseName(name);
        copied = true;
    }

    /** 다른 클래스도 같은 PostgreSQL을 쓰므로 끄지 않는다. */
    @Override
    public void stop() {
    }

    @Override
    public String getHost() {
        return server().getHost();
    }

    @Override
    public Integer getMappedPort(int port) {
        return server().getMappedPort(port);
    }
}
