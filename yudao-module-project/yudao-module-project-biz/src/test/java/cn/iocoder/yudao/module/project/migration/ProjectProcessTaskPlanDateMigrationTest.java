package cn.iocoder.yudao.module.project.migration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectProcessTaskPlanDateMigrationTest {

    private final Path repoRoot = findRepoRoot();

    @Test
    void shouldAddNullablePlanDatesWithValidatedIdempotentShape() {
        String sql = normalizedSql(repoRoot.resolve("db/project_process_task_plan_dates_migration_20260824.sql"));

        assertContainsAll(sql,
                "information_schema.tables",
                "information_schema.columns",
                "project_process_task",
                "plan_start_date",
                "plan_finish_date",
                "date",
                "signal sqlstate '45000'",
                "drop procedure if exists",
                "call project_process_task_plan_dates_migration_20260824",
                "column_count = 0");
        assertTrue(sql.contains("plan_start_date date null"), "plan_start_date must remain optional");
        assertTrue(sql.contains("plan_finish_date date null"), "plan_finish_date must remain optional");
    }

    @Test
    void shouldKeepFreshSchemasAlignedWithMigration() {
        String schema = normalizedSql(repoRoot.resolve("db/schema.sql"));
        String erpSchema = normalizedSql(repoRoot.resolve("db/project_erp_schema.sql"));

        assertContainsPlanDateColumns(schema);
        assertContainsPlanDateColumns(erpSchema);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "MAT005B_PLAN_DATE_JDBC_URL", matches = ".+")
    void shouldExecuteTwoRoundsAndRejectInvalidExistingShapeInIsolatedMySql() throws Exception {
        Class.forName("com.mysql.cj.jdbc.Driver");
        try (Connection connection = DriverManager.getConnection(
                requiredEnvironment("MAT005B_PLAN_DATE_JDBC_URL"),
                requiredEnvironment("MAT005B_PLAN_DATE_DB_USERNAME"),
                requiredEnvironment("MAT005B_PLAN_DATE_DB_PASSWORD"))) {
            assertEquals("true", requiredEnvironment("MAT005B_PLAN_DATE_ISOLATED_DB"));
            try (Statement statement = connection.createStatement()) {
                statement.execute("DROP TABLE IF EXISTS project_process_task");
                statement.execute("CREATE TABLE project_process_task ("
                        + "id BIGINT PRIMARY KEY, finish_time DATETIME NULL)");
            }

            try {
                executeMigration(connection);
                assertPlanDateShape(connection);
                executeMigration(connection);
                assertPlanDateShape(connection);

                try (Statement statement = connection.createStatement()) {
                    statement.executeUpdate("INSERT INTO project_process_task "
                            + "(id, plan_start_date, plan_finish_date) "
                            + "VALUES (1, '2026-08-25', '2026-08-29')");
                    try (ResultSet resultSet = statement.executeQuery(
                            "SELECT plan_start_date, plan_finish_date "
                                    + "FROM project_process_task WHERE id = 1")) {
                        assertTrue(resultSet.next());
                        assertEquals("2026-08-25", resultSet.getDate(1).toLocalDate().toString());
                        assertEquals("2026-08-29", resultSet.getDate(2).toLocalDate().toString());
                    }
                    statement.execute("ALTER TABLE project_process_task "
                            + "MODIFY plan_start_date VARCHAR(10) NULL");
                }

                SQLException shapeFailure = assertThrows(SQLException.class,
                        () -> executeMigration(connection));
                assertEquals("45000", shapeFailure.getSQLState());
            } finally {
                try (Statement statement = connection.createStatement()) {
                    statement.execute("DROP PROCEDURE IF EXISTS "
                            + "project_process_task_plan_dates_migration_20260824");
                    statement.execute("DROP TABLE IF EXISTS project_process_task");
                }
            }
        }
    }

    private void executeMigration(Connection connection) throws SQLException {
        String sql;
        try {
            sql = new String(Files.readAllBytes(
                    repoRoot.resolve("db/project_process_task_plan_dates_migration_20260824.sql")),
                    StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read plan-date migration", ex);
        }
        int createStart = sql.indexOf("CREATE PROCEDURE");
        int createEnd = sql.indexOf("END$$", createStart);
        assertTrue(createStart >= 0 && createEnd > createStart,
                "Migration must contain an executable procedure body");
        try (Statement statement = connection.createStatement()) {
            statement.execute("SET NAMES utf8mb4");
            statement.execute("DROP PROCEDURE IF EXISTS "
                    + "project_process_task_plan_dates_migration_20260824");
            statement.execute(sql.substring(createStart, createEnd + 3).replace("$$", ""));
            statement.execute("CALL project_process_task_plan_dates_migration_20260824()");
            statement.execute("DROP PROCEDURE IF EXISTS "
                    + "project_process_task_plan_dates_migration_20260824");
        }
    }

    private void assertPlanDateShape(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(
                     "SELECT COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT, EXTRA "
                             + "FROM information_schema.COLUMNS "
                             + "WHERE TABLE_SCHEMA = DATABASE() "
                             + "AND TABLE_NAME = 'project_process_task' "
                             + "AND COLUMN_NAME IN ('plan_start_date', 'plan_finish_date') "
                             + "ORDER BY ORDINAL_POSITION")) {
            assertTrue(resultSet.next());
            assertEquals("plan_start_date", resultSet.getString(1));
            assertEquals("date", resultSet.getString(2));
            assertEquals("YES", resultSet.getString(3));
            assertNull(resultSet.getObject(4));
            assertEquals("", resultSet.getString(5));
            assertTrue(resultSet.next());
            assertEquals("plan_finish_date", resultSet.getString(1));
            assertEquals("date", resultSet.getString(2));
            assertEquals("YES", resultSet.getString(3));
            assertNull(resultSet.getObject(4));
            assertEquals("", resultSet.getString(5));
            assertFalse(resultSet.next());
        }
    }

    private void assertContainsPlanDateColumns(String schema) {
        int tableStart = schema.indexOf("create table if not exists project_process_task");
        int tableEnd = schema.indexOf("engine=innodb", tableStart);
        assertTrue(tableStart >= 0 && tableEnd > tableStart, "Missing project_process_task table");
        String table = schema.substring(tableStart, tableEnd);
        assertTrue(table.contains("plan_start_date date null"), "Missing plan_start_date in fresh schema");
        assertTrue(table.contains("plan_finish_date date null"), "Missing plan_finish_date in fresh schema");
    }

    private String normalizedSql(Path file) {
        assertTrue(Files.exists(file), "Missing SQL file: " + file);
        try {
            return new String(Files.readAllBytes(file), StandardCharsets.UTF_8)
                    .replace("`", "").replace("\r\n", "\n").toLowerCase(Locale.ROOT);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read " + file, ex);
        }
    }

    private void assertContainsAll(String sql, String... tokens) {
        Arrays.stream(tokens).forEach(token -> assertTrue(sql.contains(token),
                "Missing migration token: " + token));
    }

    private String requiredEnvironment(String name) {
        String value = System.getenv(name);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalStateException("Missing required environment variable: " + name);
        }
        return value;
    }

    private static Path findRepoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (Path path : Arrays.asList(current, current.getParent(), current.getParent().getParent())) {
            if (path != null && Files.exists(path.resolve("db/schema.sql"))) {
                return path;
            }
        }
        throw new IllegalStateException("Cannot locate repository root from " + current);
    }

}
