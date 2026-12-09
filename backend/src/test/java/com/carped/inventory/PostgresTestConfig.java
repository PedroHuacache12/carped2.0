package com.carped.inventory;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** PostgreSQL real para las pruebas: H2 no replica índices parciales, triggers ni bloqueos. */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestConfig {
    @Bean @ServiceConnection
    PostgreSQLContainer postgres() { return new PostgreSQLContainer("postgres:16"); }
}
