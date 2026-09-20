package cn.iocoder.yudao.module.project.migration;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Static safety contract for the one-time revised-flow data migration.
 */
class ProjectRevisedFlowMigrationTest {

    private final Path repoRoot = findRepoRoot();

    @Test
    void shouldGuardUpgradeSchemaAndLeaveHistoricalContractsUnassigned() {
        String sql = normalizedSql();
        assertContainsAll(sql, "information_schema.columns", "information_schema.statistics",
                "project_process_handover_review", "project_contract", "acceptance_status", "contract_id",
                "acceptance_record_id");
        assertFalse(Pattern.compile("update\\s+`?project_base`?\\s+set[^;]*contract_id",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(sql).find(),
                "Migration must leave historical project_base.contract_id null");
    }

    @Test
    void shouldUpgradeExistingPcMenuComponentsWithoutLegacyCompatibilityPaths() {
        String sql = normalizedSql();
        assertContainsAll(sql, "update system_menu", "when 7927 then 'project/process/handover/index'",
                "when 7918 then 'project/quality/acceptance/index'",
                "when 7906 then 'project/material/inbound/index'", "coalesce(component, '') <>");
        assertFalse(sql.contains("project/processhandover/index"));
        assertFalse(sql.contains("project/acceptancerecord/index"));
        assertFalse(sql.contains("project/productinbound/index"));
    }

    @Test
    void shouldActivatePcMenusOnlyAfterAllDataValidationSucceeds() {
        String sql = normalizedSql();
        int dataProcedure = sql.indexOf("create procedure project_revised_flow_data_20260713");
        int closeInboundCursor = sql.indexOf("close inbound_cursor", dataProcedure);
        int menuUpdate = sql.indexOf("update system_menu", dataProcedure);
        int finalCommit = sql.indexOf("commit", menuUpdate);

        assertTrue(dataProcedure >= 0 && closeInboundCursor > dataProcedure,
                "Data procedure and completed inbound allocation must precede menu activation");
        assertTrue(menuUpdate > closeInboundCursor && finalCommit > menuUpdate,
                "PC menu components must activate inside the final transaction after all data validation");
        assertFalse(sql.substring(0, dataProcedure).contains("update system_menu"),
                "Schema migration must not expose new PC routes before data migration succeeds");
    }

    @Test
    void shouldClassifyReinspectionAndFailBeforeFinalizingAcceptanceType() {
        String sql = normalizedSql();
        assertContainsAll(sql, "reinspection_source_missing", "reinspection_source_cross_project",
                "reinspection_source_ambiguous", "verify_acceptance_id", "source_acceptance_id", "rework_id",
                "signal sqlstate '45000'");
        int signal = sql.indexOf("signal sqlstate '45000'");
        int finalShape = sql.indexOf("acceptance_type varchar(32) not null default 'initial'");
        assertTrue(signal >= 0 && finalShape > signal,
                "Classification failure must occur before acceptance_type NOT NULL finalization");
    }

    @Test
    void shouldPersistClassificationDiagnosticsBeforeMutatingBusinessRows() {
        String sql = normalizedSql();
        int classificationResult = sql.indexOf("'project_acceptance_record.classification'");
        int classificationFailureSignal = sql.indexOf("revised_flow_reinspection_classification_failed");
        int classificationUpdate = sql.indexOf("update project_acceptance_record a\n  join tmp_revised_acceptance_classification");
        assertTrue(classificationResult >= 0 && classificationFailureSignal > classificationResult,
                "Classification diagnostics must be persisted before the failure branch");
        assertTrue(classificationUpdate > classificationFailureSignal,
                "Business acceptance rows must not be mutated until all classification diagnostics pass");
        assertFalse(sql.contains("modify column acceptance_type varchar(32) null default null"),
                "A finalized NOT NULL acceptance_type must never be relaxed during a rerun");
    }

    @Test
    void shouldLockSchemaAndDataMigrationAndUseExplicitTransactions() {
        String sql = normalizedSql();
        int acquireLock = sql.indexOf("get_lock('project_revised_flow_20260713'");
        int schemaCall = sql.indexOf("call project_revised_flow_schema_20260713()");
        assertTrue(acquireLock >= 0 && schemaCall > acquireLock,
                "The advisory lock must cover schema changes as well as data migration");
        assertContainsAll(sql, "coalesce(v_lock_acquired, 0) <> 1", "start transaction");
        assertTrue(countOccurrences(sql, "start transaction") >= 3,
                "Classification, quantity/progress, and inbound allocation need explicit transactions");
    }

    @Test
    void shouldReReadInboundSourcesAndUseBoundedCapacitySnapshot() {
        String sql = normalizedSql();
        assertContainsAll(sql, "inbound_header_invalid", "left join project_product_inbound",
                "tmp_revised_acceptance_capacity", "remaining_qty", "acceptance_quantity_out_of_range",
                "revised_flow_schema_shape_invalid");
    }

    @Test
    void shouldBackfillOnlyValidAcceptanceQuantitiesAndPreserveVoidedStatus() {
        String sql = normalizedSql();
        assertContainsAll(sql, "invalid_acceptance_quantity", "qualified_qty +", "unqualified_qty",
                "batch_qty", "qualified", "unqualified", "mixed", "voided");
        assertTrue(Pattern.compile("case\\s+when[^;]*qualified_qty[^;]*unqualified_qty",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(sql).find());
    }

    @Test
    void shouldUseExactOrderAcceptanceProgressStatesAndFailures() {
        String sql = normalizedSql();
        assertContainsAll(sql, "invalid_project_quantity", "acceptance_total_overflow",
                "acceptance_status", "pending", "partial", "completed", "sum", "qualified_qty");
    }

    @Test
    void shouldAllocateLegacyInboundDeterministicallyWithoutSyntheticAcceptance() {
        String sql = normalizedSql();
        assertContainsAll(sql, "invalid_inbound_quantity", "no_candidate", "insufficient_capacity",
                "multiple_candidates", "order by", "project_id", "inbound_id", "acceptance_record_id",
                "for update");
        assertTrue(Pattern.compile("order\\s+by\\s+[^;]*project_id[^;]*inbound_id[^;]*(?:item_id|i\\.`?id`?)",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(sql).find(),
                "Legacy inbound cursor must use project/inbound/item order");
        assertFalse(Pattern.compile("insert\\s+into\\s+`?project_acceptance_record`?",
                Pattern.CASE_INSENSITIVE).matcher(sql).find(),
                "Migration must never invent a default acceptance record");
    }

    @Test
    void shouldPersistIdempotentDecisionsAndOutputCounts() {
        String sql = normalizedSql();
        assertContainsAll(sql, "project_revised_flow_migration_result", "migration_code", "source_table",
                "source_id", "primary key", "not exists", "success_count", "failure_count", "total_count");
    }

    private String normalizedSql() {
        Path migration = repoRoot.resolve("db/project_revised_flow_migration_20260713.sql");
        assertTrue(Files.exists(migration), "Missing migration SQL: " + migration);
        try {
            return new String(Files.readAllBytes(migration), StandardCharsets.UTF_8)
                    .replace("`", "").replace("\r\n", "\n").toLowerCase(Locale.ROOT);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read " + migration, ex);
        }
    }

    private void assertContainsAll(String sql, String... tokens) {
        Arrays.stream(tokens).forEach(token -> assertTrue(sql.contains(token),
                "Missing migration token: " + token));
    }

    private int countOccurrences(String text, String token) {
        int count = 0;
        int offset = 0;
        while ((offset = text.indexOf(token, offset)) >= 0) {
            count++;
            offset += token.length();
        }
        return count;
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
