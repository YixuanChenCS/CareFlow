package com.pm.patientservice.migration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@Component
public class PatientSchemaMigration implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PatientSchemaMigration.class);

    private final DataSource dataSource;

    public PatientSchemaMigration(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) {
        try (var connection = dataSource.getConnection()) {
            Optional<TableRef> patientTable = findPatientTable(connection.getMetaData(), connection.getSchema());
            if (patientTable.isEmpty()) {
                return;
            }

            Set<String> legacyEmailUniqueConstraintNames = findLegacyEmailUniqueConstraintNames(connection, patientTable.get());
            Set<String> legacyEmailUniqueIndexNames = findLegacyEmailUniqueIndexNames(connection.getMetaData(), patientTable.get());

            if (legacyEmailUniqueConstraintNames.isEmpty() && legacyEmailUniqueIndexNames.isEmpty()) {
                return;
            }

            try (Statement statement = connection.createStatement()) {
                for (String constraintName : legacyEmailUniqueConstraintNames) {
                    if (dropConstraint(statement, patientTable.get(), constraintName)) {
                        log.info("Dropped legacy unique constraint {} on patient.email", constraintName);
                    }
                }

                for (String indexName : legacyEmailUniqueIndexNames) {
                    if (dropIndex(statement, patientTable.get(), indexName)) {
                        log.info("Dropped legacy unique index {} on patient.email", indexName);
                    }
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to migrate patient.email unique constraint", e);
        }
    }

    private Optional<TableRef> findPatientTable(DatabaseMetaData metaData, String currentSchema) throws SQLException {
        List<TableRef> matches = new ArrayList<>();
        try (ResultSet tables = metaData.getTables(null, null, "%", new String[]{"TABLE"})) {
            while (tables.next()) {
                String tableName = tables.getString("TABLE_NAME");
                if ("patient".equalsIgnoreCase(tableName)) {
                    matches.add(new TableRef(tables.getString("TABLE_SCHEM"), tableName));
                }
            }
        }

        if (matches.isEmpty()) {
            return Optional.empty();
        }

        if (currentSchema != null) {
            return matches.stream()
                    .filter(match -> currentSchema.equalsIgnoreCase(match.schema()))
                    .findFirst()
                    .or(() -> Optional.of(matches.get(0)));
        }

        return Optional.of(matches.get(0));
    }

    private Set<String> findLegacyEmailUniqueConstraintNames(java.sql.Connection connection, TableRef tableRef) throws SQLException {
        String sql = """
                SELECT tc.constraint_name
                FROM information_schema.table_constraints tc
                JOIN information_schema.key_column_usage kcu
                  ON tc.constraint_schema = kcu.constraint_schema
                 AND tc.constraint_name = kcu.constraint_name
                WHERE LOWER(tc.table_name) = ?
                  AND LOWER(kcu.column_name) = 'email'
                  AND tc.constraint_type = 'UNIQUE'
                """;

        Set<String> constraintNames = new LinkedHashSet<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, tableRef.name().toLowerCase(Locale.ROOT));
            try (ResultSet constraints = statement.executeQuery()) {
                while (constraints.next()) {
                    constraintNames.add(constraints.getString(1));
                }
            }
        }
        return constraintNames;
    }

    private Set<String> findLegacyEmailUniqueIndexNames(DatabaseMetaData metaData, TableRef tableRef) throws SQLException {
        Map<String, Set<String>> uniqueColumnsByName = new LinkedHashMap<>();

        try (ResultSet indexes = metaData.getIndexInfo(null, tableRef.schema(), tableRef.name(), true, false)) {
            while (indexes.next()) {
                String indexName = indexes.getString("INDEX_NAME");
                String columnName = indexes.getString("COLUMN_NAME");

                if (indexName == null || columnName == null) {
                    continue;
                }

                uniqueColumnsByName.computeIfAbsent(indexName, ignored -> new java.util.LinkedHashSet<>())
                        .add(columnName.toLowerCase(Locale.ROOT));
            }
        }

        return uniqueColumnsByName.entrySet().stream()
                .filter(entry -> entry.getValue().size() == 1)
                .filter(entry -> entry.getValue().contains("email"))
                .map(Map.Entry::getKey)
                .filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
    }

    private boolean dropConstraint(Statement statement, TableRef tableRef, String constraintName) {
        String sql = "ALTER TABLE " + qualifiedName(statement, tableRef.schema(), tableRef.name())
                + " DROP CONSTRAINT " + enquote(statement, constraintName);
        try {
            statement.execute(sql);
            return true;
        } catch (SQLException ex) {
            return false;
        }
    }

    private boolean dropIndex(Statement statement, TableRef tableRef, String indexName) {
        String sql = "DROP INDEX IF EXISTS " + qualifiedName(statement, tableRef.schema(), indexName);
        try {
            statement.execute(sql);
            return true;
        } catch (SQLException ex) {
            return false;
        }
    }

    private String qualifiedName(Statement statement, String schema, String name) {
        String quotedName = enquote(statement, name);
        if (schema == null || schema.isBlank()) {
            return quotedName;
        }
        return enquote(statement, schema) + "." + quotedName;
    }

    private String enquote(Statement statement, String identifier) {
        try {
            return statement.enquoteIdentifier(identifier, true);
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to quote identifier: " + identifier, e);
        }
    }

    record TableRef(String schema, String name) {
    }
}
