package com.carped.inventory;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(PostgresTestConfig.class)
class InventoryApplicationTests {
    @Test void contextLoadsAndMigrationsApply() {}
}
