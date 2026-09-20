package cn.iocoder.yudao.module.project.migration;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectWorkReportIdempotencyMigrationTest {

    private final Path repoRoot = findRepoRoot();

    @Test
    void shouldAddNullableRequestIdAndTenantScopedUniqueIndexIdempotently() {
        String sql = normalizedSql();

        assertContainsAll(sql,
                "information_schema.tables",
                "information_schema.columns",
                "information_schema.statistics",
                "project_work_report",
                "request_id",
                "varchar(100)",
                "uk_work_report_request_id",
                "tenant_id,request_id",
                "non_unique",
                "signal sqlstate '45000'");
        assertTrue(sql.contains("request_id varchar(100) null"), "request_id must remain optional");
    }

    @Test
    void shouldRejectDuplicateHistoricalKeysBeforeCreatingUniqueIndex() {
        String sql = normalizedSql();

        assertContainsAll(sql, "request_id is not null", "group by tenant_id, request_id", "having count(*) > 1");
    }

    @Test
    void shouldKeepFreshSchemaAlignedWithMigration() {
        String schema = normalizedSql(repoRoot.resolve("db/schema.sql"));
        int tableStart = schema.indexOf("create table if not exists project_work_report");
        int tableEnd = schema.indexOf("engine=innodb", tableStart);

        assertTrue(tableStart >= 0 && tableEnd > tableStart, "Missing project_work_report table");
        String table = schema.substring(tableStart, tableEnd);
        assertContainsAll(table,
                "request_id varchar(100) null",
                "unique key uk_work_report_request_id (tenant_id, request_id)");
    }

    @Test
    void shouldAddCostLedgerWorkHoursIdempotentlyAndRejectWrongShape() {
        String sql = normalizedSql(repoRoot.resolve("db/project_cost_ledger_work_hours_migration_20260824.sql"));

        assertContainsAll(sql,
                "information_schema.tables",
                "information_schema.columns",
                "project_cost_ledger",
                "work_hours",
                "decimal(18,4)",
                "null",
                "signal sqlstate '45000'");
    }

    @Test
    void shouldKeepWorkReportAndCostLedgerSchemasAlignedWithQuantityColumns() {
        String workReportSchema = normalizedSql(repoRoot.resolve("db/schema.sql"));
        String costLedgerSchema = workReportSchema.substring(
                workReportSchema.indexOf("create table if not exists project_cost_ledger"),
                workReportSchema.indexOf("engine=innodb", workReportSchema.indexOf(
                        "create table if not exists project_cost_ledger")));
        String reportTable = workReportSchema.substring(
                workReportSchema.indexOf("create table if not exists project_work_report"),
                workReportSchema.indexOf("engine=innodb", workReportSchema.indexOf(
                        "create table if not exists project_work_report")));

        assertTrue(reportTable.contains("completed_qty decimal(18,4) null"));
        assertTrue(costLedgerSchema.contains("work_hours decimal(18,4) null"));
    }

    private String normalizedSql() {
        return normalizedSql(repoRoot.resolve("db/project_work_report_idempotency_migration_20260730.sql"));
    }

    private String normalizedSql(Path file) {
        assertTrue(Files.exists(file), "Missing SQL file: " + file);
        try {
            return new String(Files.readAllBytes(file), StandardCharsets.UTF_8)
                    .replace("`", "").toLowerCase(Locale.ROOT);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read " + file, ex);
        }
    }

    private void assertContainsAll(String sql, String... tokens) {
        Arrays.stream(tokens).forEach(token -> assertTrue(sql.contains(token),
                "Missing migration token: " + token));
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
