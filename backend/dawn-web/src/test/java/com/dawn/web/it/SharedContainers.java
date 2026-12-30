package com.dawn.web.it;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.utility.DockerImageName;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;

/**
 * Lightweight shared MySQL 8.4 + Redis 7 containers without booting a full Spring Boot context.
 * Keeps integration verification fast and low-RAM while testing real Flyway SQL, triggers,
 * indexes, Lua scripts, and distributed locks.
 */
public final class SharedContainers {

    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4.5"))
            .withDatabaseName("booking_ticket")
            .withUsername("root")
            .withPassword("testpass")
            .withTmpFs(Map.of("/var/lib/mysql", "rw"))
            .withCommand(
                    "--skip-log-bin",
                    "--innodb-flush-log-at-trx-commit=0",
                    "--innodb-doublewrite=0",
                    "--innodb-redo-log-capacity=67108864")
            .withStartupTimeout(Duration.ofMinutes(4));

    private static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379)
            .waitingFor(Wait.forLogMessage(".*Ready to accept connections.*", 1));

    private static volatile boolean initialized;
    private static HikariDataSource dataSource;
    private static JdbcTemplate jdbcTemplate;
    private static LettuceConnectionFactory redisConnectionFactory;
    private static StringRedisTemplate stringRedisTemplate;

    private SharedContainers() {}

    public static synchronized void ensureStarted() {
        if (initialized) {
            return;
        }
        Startables.deepStart(MYSQL, REDIS).join();

        HikariConfig hikari = new HikariConfig();
        hikari.setJdbcUrl(MYSQL.getJdbcUrl() + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC");
        hikari.setUsername(MYSQL.getUsername());
        hikari.setPassword(MYSQL.getPassword());
        hikari.setMaximumPoolSize(10);
        hikari.setConnectionInitSql("SET time_zone = '+00:00'");
        dataSource = new HikariDataSource(hikari);
        jdbcTemplate = new JdbcTemplate(dataSource);

        String migrationPath = "filesystem:" + Path.of("src", "main", "resources", "db", "migration", "schema")
                .toAbsolutePath();
        Flyway.configure()
                .dataSource(dataSource)
                .locations(migrationPath)
                .load()
                .migrate();

        RedisStandaloneConfiguration redisConfig = new RedisStandaloneConfiguration(
                REDIS.getHost(), REDIS.getMappedPort(6379));
        redisConnectionFactory = new LettuceConnectionFactory(redisConfig);
        redisConnectionFactory.afterPropertiesSet();
        stringRedisTemplate = new StringRedisTemplate(redisConnectionFactory);
        stringRedisTemplate.afterPropertiesSet();

        initialized = true;
    }

    public static JdbcTemplate jdbc() {
        ensureStarted();
        return jdbcTemplate;
    }

    public static StringRedisTemplate redis() {
        ensureStarted();
        return stringRedisTemplate;
    }
}
