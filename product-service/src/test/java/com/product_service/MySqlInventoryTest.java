package com.product_service;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.context.*;
import org.testcontainers.mysql.MySQLContainer;

@EnabledIfEnvironmentVariable(named="TESTCONTAINERS_MYSQL",matches="true")
class MySqlInventoryTest extends InventoryTest {
    static final MySQLContainer mysql=new MySQLContainer("mysql:8.4");
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        mysql.start();
        properties.add("spring.datasource.url",mysql::getJdbcUrl);
        properties.add("spring.datasource.username",mysql::getUsername);
        properties.add("spring.datasource.password",mysql::getPassword);
        properties.add("spring.datasource.driver-class-name",mysql::getDriverClassName);
    }
    @org.junit.jupiter.api.AfterAll static void stop() { mysql.stop(); }
}
