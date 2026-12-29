package com.product_service.repository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "VARIANT_TEST_MYSQL", matches = "true")
class ProductVariantMigrationTest {
    @Test
    void migrationEnforcesConstraints() throws Exception {
        // Dedicated disposable CI database only. Never use product_db.
        try (Connection c = DriverManager.getConnection(
                "jdbc:mysql://127.0.0.1:" + System.getenv().getOrDefault("MYSQL_TEST_PORT","3306") + "/variant_ci",
                "variant_ci", System.getenv("VARIANT_TEST_PASSWORD"));
             Statement s = c.createStatement()) {
            s.execute("CREATE TABLE brand (id INT PRIMARY KEY) ENGINE=InnoDB");
            s.execute("INSERT INTO brand VALUES (201)");
            String migration = Files.readString(Path.of("database/PROD-109-create-product-variant.sql"))
                    .replaceAll("(?m)^\\s*--.*$", "");
            for (String sql : migration.split(";")) {
                if (!sql.isBlank()) s.execute(sql);
            }
            String upgrade = Files.readString(Path.of("src/main/resources/db/migration/V2__checkout.sql"));
            for (String statement : upgrade.split(";")) if (!statement.isBlank()) s.execute(statement);
            s.executeUpdate("INSERT INTO product_variant(sku,price,quantity,brand_id) VALUES ('VALID',1.25,0,201)");
            String attributes = Files.readString(Path.of(
                    "src/main/resources/db/migration/V3__variant_manufacturer_reference_and_color.sql"));
            s.execute(attributes);
            try (ResultSet rows = s.executeQuery(
                    "SELECT manufacturer_reference, color FROM product_variant WHERE sku = 'VALID'")) {
                assertTrue(rows.next());
                assertNull(rows.getString("manufacturer_reference"));
                assertNull(rows.getString("color"));
            }
            assertThrows(SQLException.class, () -> s.executeUpdate(
                    "INSERT INTO product_variant(sku,price,quantity,brand_id) VALUES ('VALID',2,1,201)"));
            assertThrows(SQLException.class, () -> s.executeUpdate(
                    "INSERT INTO product_variant(sku,price,quantity,brand_id) VALUES ('NEG_PRICE',-1,1,201)"));
            assertThrows(SQLException.class, () -> s.executeUpdate(
                    "INSERT INTO product_variant(sku,price,quantity,brand_id) VALUES ('NEG_STOCK',1,-1,201)"));
            assertThrows(SQLException.class, () -> s.executeUpdate(
                    "INSERT INTO product_variant(sku,price,quantity,brand_id) VALUES (' ',1,1,201)"));
            assertThrows(SQLException.class, () -> s.executeUpdate(
                    "INSERT INTO product_variant(sku,price,quantity,brand_id) VALUES ('NO_BRAND',1,1,999)"));
            try (ResultSet rows = s.executeQuery("SELECT COUNT(*) FROM product_variant")) {
                assertTrue(rows.next());
                assertEquals(1, rows.getInt(1));
            }
            s.execute("DROP TABLE hold_line");
            s.execute("DROP TABLE stock_hold");
            s.execute("DROP TABLE price_history");
            s.execute("DROP TABLE product_variant");
            s.execute("DROP TABLE brand");
        }
    }
}
