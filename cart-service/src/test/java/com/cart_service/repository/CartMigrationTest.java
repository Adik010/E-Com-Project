package com.cart_service.repository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.sql.*;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="CART_TEST_MYSQL",matches="true")
class CartMigrationTest {
    @Test void migrationPreservesLegacyRowsAndEnforcesVariantUniqueness() throws Exception {
        try(Connection c=DriverManager.getConnection("jdbc:mysql://127.0.0.1:" + System.getenv().getOrDefault("MYSQL_TEST_PORT","3306") + "/cart_ci","cart_ci",System.getenv("CART_TEST_PASSWORD"));
            Statement s=c.createStatement()) {
            s.execute("CREATE TABLE cart (id BIGINT PRIMARY KEY,user_id BIGINT) ENGINE=InnoDB");
            s.execute("CREATE TABLE cart_items (id BIGINT AUTO_INCREMENT PRIMARY KEY, cart_id BIGINT NOT NULL, quantity INT DEFAULT 1, FOREIGN KEY(cart_id) REFERENCES cart(id)) ENGINE=InnoDB");
            s.execute("INSERT INTO cart(id) VALUES (1),(2)");
            s.execute("INSERT INTO cart_items(cart_id) VALUES (1),(1)");
            String migration=Files.readString(Path.of("database/CART-101-add-variant-id.sql")).replaceAll("(?m)^\\s*--.*$","");
            for(String sql:migration.split(";")) if(!sql.isBlank()) s.execute(sql);
            String upgrade = Files.readString(Path.of("src/main/resources/db/migration/V2__checkout.sql"));
            for (String statement : upgrade.split(";")) if (!statement.isBlank()) s.execute(statement);
            s.execute("INSERT INTO cart_items(cart_id,variant_id) VALUES (1,101),(1,102),(2,101)");
            assertThrows(SQLException.class,()->s.execute("INSERT INTO cart_items(cart_id,variant_id) VALUES (1,101)"));
            try(ResultSet rows=s.executeQuery("SELECT COUNT(*) FROM cart_items")) {
                assertTrue(rows.next()); assertEquals(5,rows.getInt(1));
            }
            c.setAutoCommit(false);
            s.execute("DELETE FROM cart_items WHERE cart_id=1");
            c.rollback();
            try(ResultSet rows=s.executeQuery("SELECT COUNT(*) FROM cart_items WHERE cart_id=1")) {
                assertTrue(rows.next()); assertEquals(4,rows.getInt(1));
            }
            s.execute("DROP TABLE cart_items");
            s.execute("DROP TABLE cart");
        }
    }
}
