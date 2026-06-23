package com.pm.patientservice.migration;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class PatientSchemaMigrationTest {

    @Test
    void removesLegacyUniqueConstraintFromEmail() throws SQLException {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:patient-migration;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE");

        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE patient (
                        id UUID PRIMARY KEY,
                        email VARCHAR(255) UNIQUE NOT NULL,
                        active_email VARCHAR(255),
                        deleted BOOLEAN DEFAULT FALSE
                    )
                    """);
            statement.execute("CREATE UNIQUE INDEX uk_patient_active_email ON patient(active_email)");
            statement.execute("INSERT INTO patient (id, email, active_email, deleted) VALUES (RANDOM_UUID(), 'john@example.com', NULL, TRUE)");
        }

        PatientSchemaMigration migration = new PatientSchemaMigration(dataSource);
        assertDoesNotThrow(() -> migration.run(null));

        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO patient (id, email, active_email, deleted) VALUES (RANDOM_UUID(), 'john@example.com', 'john@example.com', FALSE)");
        }
    }
}
