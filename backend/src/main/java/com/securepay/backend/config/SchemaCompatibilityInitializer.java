package com.securepay.backend.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

/**
 * Safely ensures pre-existing SentinelPay MySQL schemas allow nullable integrity_hash
 * on non-completed (PENDING/HELD/BLOCKED) transactions without dropping existing records.
 */
@Component
public class SchemaCompatibilityInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SchemaCompatibilityInitializer.class);
    private final DataSource dataSource;

    public SchemaCompatibilityInitializer(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) {
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            String product = meta.getDatabaseProductName();
            if (product == null || !product.toLowerCase().contains("mysql")) {
                return;
            }

            String query = "SELECT IS_NULLABLE FROM information_schema.COLUMNS "
                    + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'transactions' "
                    + "AND COLUMN_NAME = 'integrity_hash'";

            try (PreparedStatement ps = conn.prepareStatement(query);
                 ResultSet rs = ps.executeQuery()) {
                if (rs.next() && "NO".equalsIgnoreCase(rs.getString("IS_NULLABLE"))) {
                    try (Statement st = conn.createStatement()) {
                        st.execute("ALTER TABLE transactions MODIFY COLUMN integrity_hash VARCHAR(64) NULL");
                        log.info("Migrated transactions.integrity_hash column to NULL-allowed for pending/held/blocked states.");
                    }
                }
            }
        } catch (Exception ex) {
            log.warn("Schema compatibility check skipped or failed safely: {}", ex.getMessage());
        }
    }
}
