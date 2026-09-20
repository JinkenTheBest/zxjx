package cn.iocoder.yudao.module.project.schema;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectOutsourcingSchemaContractTest {

    private static final List<String> OUTSOURCING_TABLES = Arrays.asList(
            "project_outsourcing_vendor",
            "project_outsourcing_order",
            "project_outsourcing_order_item",
            "project_outsourcing_issue",
            "project_outsourcing_issue_item",
            "project_outsourcing_receipt",
            "project_outsourcing_receipt_item",
            "project_outsourcing_receipt_consumption_mapping",
            "project_outsourcing_virtual_outflow_allocation",
            "project_outsourcing_output_cost_allocation",
            "project_outsourcing_reconciliation",
            "project_outsourcing_reconciliation_charge",
            "project_outsourcing_reconciliation_loss",
            "project_outsourcing_reconciliation_cancel_snapshot",
            "project_outsourcing_command_dedup");

    private static final List<String> OUTSOURCING_CLEAN_ORDER = Arrays.asList(
            "project_outsourcing_reconciliation_charge",
            "project_outsourcing_reconciliation_cancel_snapshot",
            "project_outsourcing_reconciliation_loss",
            "project_outsourcing_reconciliation",
            "project_outsourcing_output_cost_allocation",
            "project_outsourcing_virtual_outflow_allocation",
            "project_outsourcing_receipt_consumption_mapping",
            "project_outsourcing_receipt_item",
            "project_outsourcing_receipt",
            "project_outsourcing_issue_item",
            "project_outsourcing_issue",
            "project_outsourcing_order_item",
            "project_outsourcing_order",
            "project_outsourcing_vendor",
            "project_outsourcing_command_dedup");

    private static final String[] COMMON_COLUMN_SPECS = specs(
            "id BIGINT NOT NULL AUTO_INCREMENT",
            "creator VARCHAR(64) NULL",
            "create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP",
            "updater VARCHAR(64) NULL",
            "update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP",
            "deleted BIT(1) NOT NULL DEFAULT b'0'",
            "tenant_id BIGINT NOT NULL DEFAULT 0");

    private static final Map<String, String[]> BUSINESS_COLUMN_SPECS = businessColumnSpecs();
    private static final Map<String, String[]> INDEX_SPECS = indexSpecs();

    private static final Pattern ENUM_DECLARATION = Pattern.compile(
            "^\\s*([A-Z][A-Z0-9_]*)\\s*\\(\\s*\"([A-Z][A-Z0-9_]*)\"");
    private static final Pattern OUTSOURCING_TABLE_DECLARATION = Pattern.compile(
            "(?mi)^\\s*CREATE TABLE IF NOT EXISTS\\s+`?(project_outsourcing_[a-z0-9_]+)`?\\s*\\(");
    private static final Pattern ERROR_CODE_CANDIDATE = Pattern.compile(
            "\\bErrorCode\\s+(OUTSOURCING_[A-Z0-9_]+)\\b");
    private static final Pattern ERROR_CODE_DECLARATION = Pattern.compile(
            "(?m)^\\s*ErrorCode\\s+(OUTSOURCING_[A-Z0-9_]+)\\s*=\\s*new\\s+ErrorCode\\(\\s*"
                    + "([0-9_]+)\\s*,\\s*\"([^\"\\r\\n]*)\"\\s*\\)\\s*;");
    private static final Pattern CHINESE_CHARACTER = Pattern.compile("[\\u4e00-\\u9fff]");
    private static final Pattern DELETE_STATEMENT = Pattern.compile(
            "\\bdelete from (project_[a-z0-9_]+)\\s*;");

    private final Path repoRoot = findRepoRoot();
    private final String schemaSql = stripSqlComments(read(repoRoot.resolve("db/schema.sql")));

    @Test
    void shouldDeclareEveryOutsourcingTableWithExactColumnContract() {
        Set<String> declaredTables = new LinkedHashSet<>();
        Matcher tableMatcher = OUTSOURCING_TABLE_DECLARATION.matcher(schemaSql);
        while (tableMatcher.find()) {
            declaredTables.add(tableMatcher.group(1).toLowerCase(Locale.ROOT));
        }
        assertEquals(new LinkedHashSet<>(OUTSOURCING_TABLES), declaredTables,
                "db/schema.sql must declare exactly the approved 15 outsourcing tables");
        assertEquals(new LinkedHashSet<>(OUTSOURCING_TABLES), BUSINESS_COLUMN_SPECS.keySet(),
                "Business column specifications must cover exactly the 15 outsourcing tables");
        assertAll(OUTSOURCING_TABLES.stream()
                .map(table -> () -> {
                    String ddl = tableDdl(schemaSql, table);
                    assertEquals(expectedColumns(table), columnDefinitions(ddl),
                            "Unexpected column definition: " + table);
                    assertTrue(ddl.endsWith("DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci"),
                            "Unexpected charset or collation: " + table);
                }));
    }

    @Test
    void shouldDeclareEveryPlannedIndexWithExactColumnOrder() {
        assertEquals(new LinkedHashSet<>(OUTSOURCING_TABLES), INDEX_SPECS.keySet(),
                "Index specifications must cover exactly the 15 outsourcing tables");
        assertAll(OUTSOURCING_TABLES.stream()
                .map(table -> () -> assertEquals(Arrays.asList(INDEX_SPECS.get(table)),
                        indexDefinitions(tableDdl(schemaSql, table)),
                        "Unexpected index definition or column order: " + table)));
    }

    @Test
    void shouldAddTenantUniqueIdempotencyAndReverseLinksToLedgers() {
        assertContainsAll(tableDdl(schemaSql, "project_stock_ledger"),
                "idempotency_key VARCHAR(100) NULL", "reverse_flag TINYINT(1) NOT NULL DEFAULT 0",
                "reverse_source_id BIGINT NULL",
                "UNIQUE KEY uk_stock_ledger_reverse_source (tenant_id, reverse_source_id)");
        assertContainsAll(tableDdl(schemaSql, "project_cost_ledger"),
                "idempotency_key VARCHAR(100) NULL", "reverse_flag TINYINT(1) NOT NULL DEFAULT 0",
                "reverse_source_id BIGINT NULL",
                "UNIQUE KEY uk_cost_ledger_idempotency (tenant_id, idempotency_key)",
                "UNIQUE KEY uk_cost_ledger_reverse_source (tenant_id, reverse_source_id)");
    }

    @Test
    void shouldKeepEveryDeterministicDomainValueInItsOwnEnum() {
        assertEnum("ProjectOutsourcingOrderStatusEnum.java", "DRAFT", "RELEASED", "IN_PROGRESS",
                "PARTIALLY_RECEIVED", "PENDING_RECONCILIATION", "RECONCILED", "CANCELLED");
        assertEnum("ProjectOutsourcingDocumentStatusEnum.java", "DRAFT", "CONFIRMED", "REVERSED");
        assertEnum("ProjectOutsourcingOrderTypeEnum.java", "PROCESSING", "REPAIR");
        assertEnum("ProjectOutsourcingOrderItemRoleEnum.java", "INPUT", "OUTPUT");
        assertEnum("ProjectOutsourcingSettlementBasisEnum.java", "FIXED", "PROCESSED_OUTPUT",
                "REPAIRED_RETURN");
        assertEnum("ProjectOutsourcingReceiptItemTypeEnum.java", "PROCESSED_OUTPUT", "INPUT_CONSUMPTION",
                "UNUSED_INPUT_RETURN", "REPAIRED_RETURN");
        assertEnum("ProjectOutsourcingLossResponsibilityEnum.java", "COMPANY", "VENDOR");
        assertEnum("ProjectOutsourcingChargeTypeEnum.java", "SERVICE_FEE", "LOSS_DEDUCTION",
                "OTHER_ADJUSTMENT");
        assertEnum("ProjectOutsourcingVendorStatusEnum.java", "ACTIVE", "DISABLED");
        assertEnum("ProjectOutsourcingDedupStatusEnum.java", "PENDING", "SUCCEEDED");
    }

    @Test
    void shouldDeclareContinuousUniqueOutsourcingErrorCodesWithChineseMessages() {
        Path path = repoRoot.resolve("yudao-module-project/yudao-module-project-biz/src/main/java/"
                + "cn/iocoder/yudao/module/project/enums/ErrorCodeConstants.java");
        String source = stripJavaComments(read(path));

        int candidateCount = countMatches(ERROR_CODE_CANDIDATE, source);
        Set<String> names = new LinkedHashSet<>();
        Set<Long> codes = new LinkedHashSet<>();
        Matcher matcher = ERROR_CODE_DECLARATION.matcher(source);
        while (matcher.find()) {
            assertTrue(names.add(matcher.group(1)), "Duplicate outsourcing error-code name: " + matcher.group(1));
            long code = Long.parseLong(matcher.group(2).replace("_", ""));
            assertTrue(codes.add(code), "Duplicate outsourcing error code: " + matcher.group(2));
            assertTrue(CHINESE_CHARACTER.matcher(matcher.group(3)).find(),
                    "Outsourcing error message must contain Chinese: " + matcher.group(1));
        }

        assertEquals(34, candidateCount, "Expected exactly 34 OUTSOURCING_ ErrorCode declarations");
        assertEquals(candidateCount, names.size(),
                "Every OUTSOURCING_ ErrorCode declaration must match the exact declaration syntax");
        assertEquals(34, codes.size(), "Outsourcing error codes must be unique");
        for (long code = 1_050_402_000L; code <= 1_050_402_033L; code++) {
            assertTrue(codes.contains(code), "Missing continuous outsourcing error code: " + code);
        }
    }

    @Test
    void shouldProvideGuardedRepeatableUpgradeMigration() {
        Path migration = repoRoot.resolve("db/project_outsourcing_migration_20260723.sql");
        assertTrue(Files.exists(migration), "Missing outsourcing upgrade migration");
        String sql = normalized(read(migration));

        assertOrdered(sql,
                "select get_lock('project_outsourcing_migration_20260723', 0) into v_lock_acquired",
                "if coalesce(v_lock_acquired, 0) <> 1 then",
                "outsourcing_migration_lock_unavailable");
        assertOrdered(sql,
                "set @project_outsourcing_migration_error = null",
                "create procedure project_outsourcing_migration_20260723()",
                "declare exit handler for sqlexception begin",
                "get diagnostics condition 1 v_error_message = message_text",
                "set @project_outsourcing_migration_error = left(v_error_message, 64)",
                "if v_lock_acquired = 1 then",
                "select release_lock('project_outsourcing_migration_20260723') into v_lock_release",
                "end if; end;");
        assertFalse(sql.contains("resignal"),
                "The migration procedure must return normally so the outer script can drop it");
        assertTrue(countOccurrences(sql,
                "select release_lock('project_outsourcing_migration_20260723') into v_lock_release") >= 2,
                "Migration must release the lock on both error and success paths");
        int finalRelease = sql.lastIndexOf(
                "select release_lock('project_outsourcing_migration_20260723') into v_lock_release");
        assertOrderedFrom(sql, finalRelease,
                "set v_lock_acquired = 0",
                "if coalesce(v_lock_release, 0) <> 1 then",
                "outsourcing_migration_lock_release_failed");
        int migrationCall = sql.lastIndexOf("call project_outsourcing_migration_20260723()");
        assertOrderedFrom(sql, migrationCall,
                "drop procedure if exists project_outsourcing_migration_20260723",
                "set @project_outsourcing_migration_failure_sql = if(",
                "concat('select 1 from ', replace(@project_outsourcing_migration_error, '', ''), '')",
                "prepare project_outsourcing_migration_failure from @project_outsourcing_migration_failure_sql",
                "execute project_outsourcing_migration_failure");
        assertFalse(sql.contains("prepare signal"), "MySQL 8.4 does not support PREPARE SIGNAL");

        assertContainsAll(sql,
                "column_name = 'idempotency_key' and column_type = 'varchar(100)' and is_nullable = 'yes'",
                "column_name = 'reverse_flag' and column_type = 'tinyint(1)' and is_nullable = 'no'",
                "column_name = 'reverse_source_id' and column_type = 'bigint' and is_nullable = 'yes'",
                "outsourcing_cost_ledger_column_shape_invalid");
        int reversePrecheck = sql.indexOf("outsourcing_reverse_source_conflict");
        int firstCostAlter = sql.indexOf("alter table project_cost_ledger");
        int stockUnique = sql.indexOf("add unique key uk_stock_ledger_reverse_source");
        int costUnique = sql.indexOf("add unique key uk_cost_ledger_reverse_source");
        int partialTablePreflight = sql.indexOf("outsourcing_partial_schema_shape_conflict tables");
        int columnHashPreflight = sql.indexOf("outsourcing_partial_schema_shape_conflict columns");
        int indexHashPreflight = sql.indexOf("outsourcing_partial_schema_shape_conflict indexes");
        int costColumnShapePreflight = sql.indexOf("outsourcing_cost_ledger_column_shape_invalid");
        int stockIndexShapePreflight = sql.indexOf("outsourcing_index_shape_invalid stock_reverse");
        int costIdempotencyIndexShapePreflight = sql.indexOf("outsourcing_index_shape_invalid cost_idempotency");
        int costReverseIndexShapePreflight = sql.indexOf("outsourcing_index_shape_invalid cost_reverse");
        int costIdempotencyDataPreflight = sql.indexOf("outsourcing_cost_idempotency_conflict");
        int costTableShapePreflight = sql.indexOf("outsourcing_cost_ledger_table_shape_invalid");
        int stockReverseColumnShapePreflight = sql.indexOf("outsourcing_stock_reverse_source_column_shape_invalid");
        assertContainsAll(sql,
                "table_name = 'project_cost_ledger' and engine = 'innodb'",
                "table_collation = 'utf8mb4_unicode_ci' and table_type = 'base table'",
                "table_name = 'project_stock_ledger' and column_name = 'reverse_source_id'",
                "column_type = 'bigint' and is_nullable = 'yes' and column_default is null",
                "collation_name is null and extra = ''");
        assertTrue(costTableShapePreflight >= 0 && costTableShapePreflight < firstCostAlter
                        && stockReverseColumnShapePreflight >= 0
                        && stockReverseColumnShapePreflight < firstCostAlter,
                "Base ledger table and stock reverse-source column shape guards must precede migration DDL");
        assertTrue(partialTablePreflight >= 0 && columnHashPreflight > partialTablePreflight
                        && indexHashPreflight > columnHashPreflight
                        && reversePrecheck > indexHashPreflight && firstCostAlter > indexHashPreflight,
                "Per-table partial-schema fingerprints must precede migration DDL");
        assertTrue(reversePrecheck >= 0 && firstCostAlter > reversePrecheck
                        && stockUnique > reversePrecheck && costUnique > reversePrecheck,
                "Reverse-source precheck must precede cost-ledger changes and both unique indexes");
        assertTrue(sql.indexOf("outsourcing_cost_ledger_column_shape_invalid") < stockUnique,
                "Cost-ledger column shape guard must run before ledger indexes");
        assertTrue(costColumnShapePreflight > indexHashPreflight && costColumnShapePreflight < firstCostAlter
                        && stockIndexShapePreflight < firstCostAlter
                        && costIdempotencyIndexShapePreflight < firstCostAlter
                        && costReverseIndexShapePreflight < firstCostAlter
                        && costIdempotencyDataPreflight < firstCostAlter,
                "Every ledger column, named-index, and duplicate-key preflight must precede migration DDL");

        String[] createTokens = new String[OUTSOURCING_TABLES.size()];
        for (int i = 0; i < OUTSOURCING_TABLES.size(); i++) {
            createTokens[i] = "create table if not exists " + OUTSOURCING_TABLES.get(i) + " (";
        }
        assertEquals(15, countOccurrences(sql, "create table if not exists project_outsourcing_"),
                "Migration must create exactly 15 outsourcing tables");
        assertOrdered(sql, createTokens);
        int lastCreate = sql.indexOf(createTokens[createTokens.length - 1]);
        int finalTableShapeGuard = sql.lastIndexOf("outsourcing_schema_shape_conflict tables");
        int finalColumnShapeGuard = sql.lastIndexOf("outsourcing_schema_shape_conflict columns");
        int finalIndexShapeGuard = sql.lastIndexOf("outsourcing_schema_shape_conflict indexes");
        assertTrue(finalTableShapeGuard > lastCreate && finalColumnShapeGuard > finalTableShapeGuard
                        && finalIndexShapeGuard > finalColumnShapeGuard,
                "Final schema-shape guards must follow all table creation");
        assertContainsAll(sql,
                "set message_text = 'outsourcing_schema_shape_conflict tables'",
                "concat('outsourcing_schema_shape_conflict columns ', v_schema_column_hash)",
                "concat('outsourcing_schema_shape_conflict indexes ', v_schema_index_hash)");
        assertContainsAll(sql,
                "set v_existing_table_name = null",
                "case actual.table_name",
                "outsourcing_partial_schema_shape_conflict tables",
                "outsourcing_partial_schema_shape_conflict columns",
                "outsourcing_partial_schema_shape_conflict indexes");
    }

    @Test
    void shouldRecoverEveryValidPartialPrefixAndDeclareForwardOnlyReleaseContract() {
        String migration = read(repoRoot.resolve(
                "db/project_outsourcing_migration_20260723.sql")).toLowerCase(Locale.ROOT);
        String verifier = normalized(read(repoRoot.resolve(
                "script/docker/verify-project-outsourcing-migration.ps1")));

        assertContainsAll(migration,
                "database migration is forward-only",
                "application rollback is allowed only to a version that supports",
                "post-migration schema and multi-row output-cost split semantics",
                "no down migration is provided");
        assertContainsAll(verifier,
                "for ($prefixcount = 1; $prefixcount -le 14; $prefixcount++)",
                "recoverable-partial-prefix-$prefixcount",
                "drop missing suffix after prefix $prefixcount",
                "assert-schemacontract -phase $phase",
                "recoverable-partial-old-output-index");
    }

    @Test
    void shouldVerifyMalformedBaseLedgerPreflightWithoutSchemaOrRoutineDrift() {
        String verifier = normalized(read(repoRoot.resolve(
                "script/docker/verify-project-outsourcing-migration.ps1")));

        assertContainsAll(verifier,
                "$targettablenames = @($outsourcingcolumns.keys) + @('project_stock_ledger', 'project_cost_ledger')",
                "target_tables_sha256=",
                "target_columns_sha256=",
                "target_statistics_sha256=",
                "sha2(group_concat(concat_ws",
                "from information_schema.tables where table_schema = database()",
                "from information_schema.columns where table_schema = database()",
                "from information_schema.statistics where table_schema = database()",
                "routines=",
                "routine_name = ''project_outsourcing_migration_20260723''");
        assertFalse(verifier.contains("cleanup migration routine"),
                "The verifier must not compensate for migration routine cleanup");
        assertContainsAll(verifier,
                "$routinecount = @(invoke-mysqlquery -step \"$step assert migration routine cleanup\"",
                "if ([int] $routinecount -ne 0)",
                "left project_outsourcing_migration_20260723 routine behind");
        assertContainsAll(verifier,
                "malformed-cost-ledger-engine-preflight",
                "alter table project_cost_ledger engine=memory",
                "outsourcing_cost_ledger_table_shape_invalid",
                "malformed-cost-ledger-collation-preflight",
                "alter table project_cost_ledger default character set utf8mb4 collate utf8mb4_bin",
                "malformed-stock-reverse-column-preflight",
                "modify column reverse_source_id text null",
                "outsourcing_stock_reverse_source_column_shape_invalid");
        assertContainsAll(verifier,
                "$malformedcostenginestatebefore = get-migrationtargetschemastate",
                "$malformedcostenginestateafter = get-migrationtargetschemastate",
                "$malformedcostcollationstatebefore = get-migrationtargetschemastate",
                "$malformedcostcollationstateafter = get-migrationtargetschemastate",
                "$malformedstockcolumnstatebefore = get-migrationtargetschemastate",
                "$malformedstockcolumnstateafter = get-migrationtargetschemastate",
                "if ($malformedcostenginestateafter -cne $malformedcostenginestatebefore)",
                "if ($malformedcostcollationstateafter -cne $malformedcostcollationstatebefore)",
                "if ($malformedstockcolumnstateafter -cne $malformedstockcolumnstatebefore)");
        assertContainsAll(verifier,
                "$malformedschemastatebefore = get-migrationtargetschemastate",
                "$malformedschemastateafter = get-migrationtargetschemastate",
                "if ($malformedschemastateafter -cne $malformedschemastatebefore)",
                "$invalidupgradestatebefore = get-migrationtargetschemastate",
                "$invalidupgradestateafter = get-migrationtargetschemastate",
                "if ($invalidupgradestateafter -cne $invalidupgradestatebefore)");
    }

    @Test
    void shouldUpgradeOutputCostAllocationUniqueKeyWithoutRejectingEitherLegalSchemaShape() {
        String migration = normalized(read(repoRoot.resolve(
                "db/project_outsourcing_migration_20260723.sql")));
        String verifier = normalized(read(repoRoot.resolve(
                "script/docker/verify-project-outsourcing-migration.ps1")));

        assertContainsAll(migration,
                "actual.index_hash = '1dbf26940025ae23bf0df1cf3ab46e0303dfd1a72f3037f4e8e7bc7f96e2c765'",
                "then 'd8e7e2f9bcb7a679a2b869333ad7181f6c99bf4e35a038c6c4dfdbfade9f8450'",
                "v_index_columns = 'consumption_allocation_id,tenant_id'",
                "drop index uk_outsourcing_output_consumption",
                "add unique key uk_outsourcing_output_consumption "
                        + "(consumption_allocation_id, output_receipt_item_id, tenant_id)",
                "v_index_columns <> 'consumption_allocation_id,output_receipt_item_id,tenant_id'",
                "outsourcing_index_shape_invalid output_consumption");
        assertContainsAll(verifier,
                "$expectedindexfingerprint = '6d186f72be7c522105466ea90ba08c938a2dd27414355597ce47fffd7337d70c'",
                "project_outsourcing_output_cost_allocation|uk_outsourcing_output_consumption|0|"
                        + "consumption_allocation_id,output_receipt_item_id,tenant_id",
                "legacy-output-cost-index-upgrade",
                "drop index uk_outsourcing_output_consumption, add unique key",
                "uk_outsourcing_output_consumption (consumption_allocation_id, tenant_id)",
                "legacy-output-cost-existing-row",
                "legacy-output-cost-second-output",
                "legacy-output-cost-duplicate-segment",
                "legacy output cost allocation rows were not preserved");
    }

    @Test
    void shouldPreflightDuplicateCostReverseSourcesWithoutSchemaDrift() {
        String verifier = normalized(read(repoRoot.resolve(
                "script/docker/verify-project-outsourcing-migration.ps1")));

        assertContainsAll(verifier,
                "duplicate-ledger-reverse-source-preflight",
                "alter table project_cost_ledger add column reverse_source_id bigint null after remark",
                "update project_cost_ledger set reverse_source_id=98723201 where id=98723201",
                "outsourcing_reverse_source_conflict",
                "$duplicatereversestatebefore = get-migrationtargetschemastate",
                "$duplicatereversestateafter = get-migrationtargetschemastate",
                "if ($duplicatereversestateafter -cne $duplicatereversestatebefore)");
    }

    @Test
    void shouldCleanOutsourcingFactsInReverseDependencyOrder() {
        String clean = normalized(read(repoRoot.resolve(
                "yudao-module-project/yudao-module-project-biz/src/test/resources/sql/clean.sql")));
        List<String> outsourcingDeletes = new ArrayList<>();
        Matcher matcher = DELETE_STATEMENT.matcher(clean);
        while (matcher.find()) {
            if (matcher.group(1).startsWith("project_outsourcing_")) {
                outsourcingDeletes.add(matcher.group(1));
            }
        }
        assertEquals(OUTSOURCING_CLEAN_ORDER, outsourcingDeletes,
                "Outsourcing tables must be cleaned exactly once in reverse dependency order");

        int costLedger = clean.indexOf("delete from project_cost_ledger;");
        int stockLedger = clean.indexOf("delete from project_stock_ledger;");
        assertTrue(costLedger >= 0 && stockLedger >= 0, "Missing project ledger cleanup");
        for (String table : OUTSOURCING_CLEAN_ORDER) {
            int tableDelete = clean.indexOf("delete from " + table + ";");
            assertTrue(tableDelete < costLedger && tableDelete < stockLedger,
                    "Outsourcing cleanup must precede both project ledgers: " + table);
        }
    }

    @Test
    void shouldNotLeakOutsourcingTablesIntoOptionalSchemas() {
        for (String fileName : Arrays.asList("db/project_erp_schema.sql", "db/project_mes_schema.sql")) {
            Path path = repoRoot.resolve(fileName);
            if (Files.exists(path)) {
                assertFalse(normalized(read(path)).contains("project_outsourcing_"),
                        "Outsourcing tables belong only to db/schema.sql: " + fileName);
            }
        }
    }

    private void assertEnum(String fileName, String... values) {
        Path path = repoRoot.resolve("yudao-module-project/yudao-module-project-biz/src/main/java/"
                + "cn/iocoder/yudao/module/project/enums/outsourcing/" + fileName);
        assertTrue(Files.exists(path), "Missing outsourcing enum: " + fileName);
        Set<String> expected = new LinkedHashSet<>(Arrays.asList(values));
        assertEquals(expected, enumConstants(read(path), fileName),
                "Unexpected enum constant set: " + fileName);
    }

    private Set<String> enumConstants(String source, String fileName) {
        String withoutComments = stripJavaComments(source);
        Matcher enumStart = Pattern.compile(
                "\\benum\\s+[A-Za-z_$][A-Za-z0-9_$]*(?:\\s+implements\\s+[^\\{]+)?\\s*\\{")
                .matcher(withoutComments);
        assertTrue(enumStart.find(), "Cannot locate enum declaration: " + fileName);
        int constantsEnd = findTopLevelSemicolon(withoutComments, enumStart.end());
        assertTrue(constantsEnd > enumStart.end(), "Cannot locate enum constant terminator: " + fileName);

        Set<String> constants = new LinkedHashSet<>();
        for (String declaration : splitTopLevel(withoutComments.substring(enumStart.end(), constantsEnd))) {
            Matcher constant = ENUM_DECLARATION.matcher(declaration);
            assertTrue(constant.find(), "Cannot parse enum constant declaration in " + fileName + ": " + declaration);
            assertEquals(constant.group(1), constant.group(2),
                    "Enum constant and exposed value must match in " + fileName);
            assertTrue(constants.add(constant.group(1)),
                    "Duplicate enum constant in " + fileName + ": " + constant.group(1));
        }
        return constants;
    }

    private Map<String, String> expectedColumns(String table) {
        Map<String, String> expected = columnDefinitions(COMMON_COLUMN_SPECS);
        expected.putAll(columnDefinitions(BUSINESS_COLUMN_SPECS.get(table)));
        return expected;
    }

    private Map<String, String> columnDefinitions(String ddl) {
        int bodyStart = ddl.indexOf('(');
        int bodyEnd = ddl.lastIndexOf(") ENGINE=InnoDB");
        assertTrue(bodyStart >= 0 && bodyEnd > bodyStart, "Cannot locate table column body");
        Map<String, String> columns = new LinkedHashMap<>();
        for (String rawLine : ddl.substring(bodyStart + 1, bodyEnd).split("\\R")) {
            String line = normalizeDeclaration(rawLine);
            if (line.isEmpty() || isIndexDeclaration(line)) {
                continue;
            }
            int comment = line.indexOf(" COMMENT ");
            if (comment >= 0) {
                line = line.substring(0, comment);
            }
            int separator = line.indexOf(' ');
            assertTrue(separator > 0, "Cannot parse column declaration: " + rawLine);
            String name = line.substring(0, separator);
            assertFalse(columns.containsKey(name), "Duplicate column declaration: " + name);
            columns.put(name, line.substring(separator + 1));
        }
        return columns;
    }

    private Map<String, String> columnDefinitions(String[] specs) {
        Map<String, String> columns = new LinkedHashMap<>();
        for (String spec : specs) {
            int separator = spec.indexOf(' ');
            columns.put(spec.substring(0, separator), spec.substring(separator + 1));
        }
        return columns;
    }

    private List<String> indexDefinitions(String ddl) {
        List<String> indexes = new ArrayList<>();
        for (String rawLine : ddl.split("\\R")) {
            String line = normalizeDeclaration(rawLine);
            if (isIndexDeclaration(line)) {
                indexes.add(line);
            }
        }
        return indexes;
    }

    private boolean isIndexDeclaration(String line) {
        return line.startsWith("PRIMARY KEY ") || line.startsWith("UNIQUE KEY ") || line.startsWith("KEY ");
    }

    private String normalizeDeclaration(String line) {
        String normalized = line.replace("`", "").trim();
        if (normalized.endsWith(",")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized.replaceAll("\\s+", " ")
                .replaceAll("\\s*,\\s*", ", ")
                .replaceAll("\\((\\d+),\\s*(\\d+)\\)", "($1,$2)");
    }

    private String tableDdl(String sql, String tableName) {
        String startToken = "CREATE TABLE IF NOT EXISTS " + tableName + " (";
        int start = sql.indexOf(startToken);
        assertTrue(start >= 0, "Missing schema table: " + tableName);
        int end = sql.indexOf(") ENGINE=InnoDB", start);
        assertTrue(end > start, "Cannot locate schema table end: " + tableName);
        int collationEnd = sql.indexOf(" COMMENT=", end);
        assertTrue(collationEnd > end, "Cannot locate schema table collation: " + tableName);
        return sql.substring(start, collationEnd);
    }

    private void assertOrdered(String text, String... tokens) {
        assertOrderedFrom(text, -1, tokens);
    }

    private void assertOrderedFrom(String text, int start, String... tokens) {
        int previous = start;
        for (String token : tokens) {
            int current = text.indexOf(token, previous + 1);
            assertTrue(current > previous, "Missing or out-of-order token: " + token);
            previous = current;
        }
    }

    private void assertContainsAll(String text, String... tokens) {
        for (String token : tokens) {
            assertTrue(text.contains(token), "Missing contract token: " + token);
        }
    }

    private int countMatches(Pattern pattern, String text) {
        int count = 0;
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            count++;
        }
        return count;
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

    private int findTopLevelSemicolon(String text, int start) {
        int parentheses = 0;
        int braces = 0;
        char quote = 0;
        boolean escaped = false;
        for (int i = start; i < text.length(); i++) {
            char current = text.charAt(i);
            if (quote != 0) {
                if (escaped) {
                    escaped = false;
                } else if (current == 92) {
                    escaped = true;
                } else if (current == quote) {
                    quote = 0;
                }
                continue;
            }
            if (current == 34 || current == 39) {
                quote = current;
            } else if (current == '(') {
                parentheses++;
            } else if (current == ')') {
                parentheses--;
            } else if (current == '{') {
                braces++;
            } else if (current == '}') {
                braces--;
            } else if (current == ';' && parentheses == 0 && braces == 0) {
                return i;
            }
        }
        return -1;
    }

    private List<String> splitTopLevel(String text) {
        List<String> declarations = new ArrayList<>();
        int start = 0;
        int parentheses = 0;
        int braces = 0;
        char quote = 0;
        boolean escaped = false;
        for (int i = 0; i < text.length(); i++) {
            char current = text.charAt(i);
            if (quote != 0) {
                if (escaped) {
                    escaped = false;
                } else if (current == 92) {
                    escaped = true;
                } else if (current == quote) {
                    quote = 0;
                }
                continue;
            }
            if (current == 34 || current == 39) {
                quote = current;
            } else if (current == '(') {
                parentheses++;
            } else if (current == ')') {
                parentheses--;
            } else if (current == '{') {
                braces++;
            } else if (current == '}') {
                braces--;
            } else if (current == ',' && parentheses == 0 && braces == 0) {
                declarations.add(text.substring(start, i));
                start = i + 1;
            }
        }
        declarations.add(text.substring(start));
        return declarations;
    }

    private String stripJavaComments(String source) {
        StringBuilder result = new StringBuilder(source.length());
        boolean lineComment = false;
        boolean blockComment = false;
        char quote = 0;
        boolean escaped = false;
        for (int i = 0; i < source.length(); i++) {
            char current = source.charAt(i);
            char next = i + 1 < source.length() ? source.charAt(i + 1) : 0;
            if (lineComment) {
                if (current == '\n' || current == '\r') {
                    lineComment = false;
                    result.append(current);
                }
            } else if (blockComment) {
                if (current == '*' && next == '/') {
                    blockComment = false;
                    i++;
                } else if (current == '\n' || current == '\r') {
                    result.append(current);
                }
            } else if (quote != 0) {
                result.append(current);
                if (escaped) {
                    escaped = false;
                } else if (current == 92) {
                    escaped = true;
                } else if (current == quote) {
                    quote = 0;
                }
            } else if (current == 34 || current == 39) {
                quote = current;
                result.append(current);
            } else if (current == '/' && next == '/') {
                lineComment = true;
                i++;
            } else if (current == '/' && next == '*') {
                blockComment = true;
                i++;
            } else {
                result.append(current);
            }
        }
        return result.toString();
    }

    private String normalized(String text) {
        return stripSqlComments(text).replace("`", "").toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ").trim();
    }

    private String stripSqlComments(String source) {
        StringBuilder result = new StringBuilder(source.length());
        boolean lineComment = false;
        boolean blockComment = false;
        char quote = 0;
        boolean escaped = false;
        for (int i = 0; i < source.length(); i++) {
            char current = source.charAt(i);
            char next = i + 1 < source.length() ? source.charAt(i + 1) : 0;
            if (lineComment) {
                if (current == '\n' || current == '\r') {
                    lineComment = false;
                    result.append(current);
                }
            } else if (blockComment) {
                if (current == '*' && next == '/') {
                    blockComment = false;
                    i++;
                } else if (current == '\n' || current == '\r') {
                    result.append(current);
                }
            } else if (quote != 0) {
                result.append(current);
                if (escaped) {
                    escaped = false;
                } else if (current == 92) {
                    escaped = true;
                } else if (current == quote && next == quote) {
                    result.append(next);
                    i++;
                } else if (current == quote) {
                    quote = 0;
                }
            } else if (current == 39 || current == 34) {
                quote = current;
                result.append(current);
            } else if ((current == '-' && next == '-') || current == '#') {
                lineComment = true;
                if (current == '-') {
                    i++;
                }
            } else if (current == '/' && next == '*') {
                blockComment = true;
                i++;
            } else {
                result.append(current);
            }
        }
        return result.toString();
    }

    private String read(Path path) {
        try {
            return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read " + path, ex);
        }
    }

    private static String[] specs(String... values) {
        return values;
    }

    private static Map<String, String[]> businessColumnSpecs() {
        Map<String, String[]> specs = new LinkedHashMap<>();
        specs.put("project_outsourcing_vendor", specs(
                "vendor_code VARCHAR(64) NOT NULL",
                "vendor_name VARCHAR(200) NOT NULL",
                "status VARCHAR(32) NOT NULL",
                "contact_name VARCHAR(100) NULL",
                "contact_phone VARCHAR(64) NULL",
                "tax_number VARCHAR(64) NULL",
                "default_tax_rate DECIMAL(8,4) NOT NULL",
                "remark VARCHAR(500) NULL"));
        specs.put("project_outsourcing_order", specs(
                "order_no VARCHAR(64) NOT NULL",
                "project_id BIGINT NOT NULL",
                "plan_approval_id BIGINT NOT NULL",
                "vendor_id BIGINT NOT NULL",
                "vendor_code_snapshot VARCHAR(64) NOT NULL",
                "vendor_name_snapshot VARCHAR(200) NOT NULL",
                "order_type VARCHAR(32) NOT NULL",
                "currency VARCHAR(8) NOT NULL DEFAULT 'CNY'",
                "planned_start_date DATE NULL",
                "planned_end_date DATE NULL",
                "status VARCHAR(32) NOT NULL",
                "released_by BIGINT NULL",
                "released_at DATETIME NULL",
                "reconciliation_time DATETIME NULL",
                "cancel_reason VARCHAR(500) NULL",
                "remark VARCHAR(500) NULL"));
        specs.put("project_outsourcing_order_item", specs(
                "order_id BIGINT NOT NULL",
                "item_role VARCHAR(32) NOT NULL",
                "return_of_item_id BIGINT NULL",
                "material_id BIGINT NOT NULL",
                "material_code_snapshot VARCHAR(64) NOT NULL",
                "material_name_snapshot VARCHAR(200) NOT NULL",
                "spec_model_snapshot VARCHAR(200) NULL",
                "unit_snapshot VARCHAR(32) NOT NULL",
                "planned_quantity DECIMAL(18,4) NOT NULL",
                "cancelled_quantity DECIMAL(18,4) NOT NULL DEFAULT 0",
                "settlement_basis VARCHAR(32) NOT NULL",
                "settlement_quantity DECIMAL(18,4) NOT NULL",
                "tax_included_unit_price DECIMAL(18,2) NOT NULL",
                "tax_rate DECIMAL(8,4) NOT NULL",
                "remark VARCHAR(500) NULL"));
        specs.put("project_outsourcing_issue", specs(
                "issue_no VARCHAR(64) NOT NULL",
                "order_id BIGINT NOT NULL",
                "project_id BIGINT NOT NULL",
                "status VARCHAR(32) NOT NULL",
                "request_id VARCHAR(100) NULL",
                "confirmed_by BIGINT NULL",
                "confirmed_at DATETIME NULL",
                "reverse_request_id VARCHAR(100) NULL",
                "reversed_by BIGINT NULL",
                "reversed_at DATETIME NULL",
                "reverse_reason VARCHAR(500) NULL",
                "remark VARCHAR(500) NULL"));
        specs.put("project_outsourcing_issue_item", specs(
                "issue_id BIGINT NOT NULL",
                "order_item_id BIGINT NOT NULL",
                "material_id BIGINT NOT NULL",
                "material_code_snapshot VARCHAR(64) NOT NULL",
                "material_name_snapshot VARCHAR(200) NOT NULL",
                "spec_model_snapshot VARCHAR(200) NULL",
                "unit_snapshot VARCHAR(32) NOT NULL",
                "quantity DECIMAL(18,4) NOT NULL",
                "inventory_unit_cost DECIMAL(18,2) NULL",
                "source_warehouse_code VARCHAR(64) NOT NULL",
                "source_warehouse_name VARCHAR(200) NULL",
                "target_warehouse_code VARCHAR(64) NOT NULL",
                "target_warehouse_name VARCHAR(200) NULL",
                "source_stock_ledger_id BIGINT NULL",
                "target_stock_ledger_id BIGINT NULL"));
        specs.put("project_outsourcing_receipt", specs(
                "receipt_no VARCHAR(64) NOT NULL",
                "order_id BIGINT NOT NULL",
                "project_id BIGINT NOT NULL",
                "status VARCHAR(32) NOT NULL",
                "request_id VARCHAR(100) NULL",
                "confirmed_by BIGINT NULL",
                "confirmed_at DATETIME NULL",
                "reverse_request_id VARCHAR(100) NULL",
                "reversed_by BIGINT NULL",
                "reversed_at DATETIME NULL",
                "reverse_reason VARCHAR(500) NULL",
                "remark VARCHAR(500) NULL"));
        specs.put("project_outsourcing_receipt_item", specs(
                "receipt_id BIGINT NOT NULL",
                "order_item_id BIGINT NOT NULL",
                "item_type VARCHAR(32) NOT NULL",
                "material_id BIGINT NOT NULL",
                "material_code_snapshot VARCHAR(64) NOT NULL",
                "material_name_snapshot VARCHAR(200) NOT NULL",
                "spec_model_snapshot VARCHAR(200) NULL",
                "unit_snapshot VARCHAR(32) NOT NULL",
                "quantity DECIMAL(18,4) NOT NULL",
                "source_warehouse_code VARCHAR(64) NULL",
                "source_warehouse_name VARCHAR(200) NULL",
                "target_warehouse_code VARCHAR(64) NULL",
                "target_warehouse_name VARCHAR(200) NULL",
                "source_stock_ledger_id BIGINT NULL",
                "target_stock_ledger_id BIGINT NULL"));
        specs.put("project_outsourcing_receipt_consumption_mapping", specs(
                "receipt_id BIGINT NOT NULL",
                "output_receipt_item_id BIGINT NOT NULL",
                "sort_no INT NOT NULL",
                "source_issue_item_id BIGINT NOT NULL",
                "quantity DECIMAL(18,4) NOT NULL"));
        specs.put("project_outsourcing_virtual_outflow_allocation", specs(
                "outflow_type VARCHAR(32) NOT NULL",
                "outflow_id BIGINT NOT NULL",
                "outflow_item_id BIGINT NOT NULL",
                "source_issue_item_id BIGINT NOT NULL",
                "source_stock_ledger_id BIGINT NOT NULL",
                "quantity DECIMAL(18,4) NOT NULL",
                "unit_cost DECIMAL(18,2) NOT NULL",
                "amount DECIMAL(18,2) NOT NULL"));
        specs.put("project_outsourcing_output_cost_allocation", specs(
                "output_receipt_item_id BIGINT NOT NULL",
                "consumption_allocation_id BIGINT NOT NULL",
                "allocated_input_quantity DECIMAL(18,4) NOT NULL",
                "allocated_input_cost DECIMAL(18,2) NOT NULL",
                "output_quantity DECIMAL(18,4) NOT NULL",
                "service_gross_amount DECIMAL(18,2) NOT NULL",
                "service_net_amount DECIMAL(18,2) NOT NULL",
                "service_tax_amount DECIMAL(18,2) NOT NULL",
                "output_unit_cost DECIMAL(18,2) NOT NULL",
                "rounding_remainder DECIMAL(18,2) NOT NULL DEFAULT 0"));
        specs.put("project_outsourcing_reconciliation", specs(
                "reconciliation_no VARCHAR(64) NOT NULL",
                "order_id BIGINT NOT NULL",
                "project_id BIGINT NOT NULL",
                "status VARCHAR(32) NOT NULL",
                "active_slot TINYINT NULL",
                "service_gross_amount DECIMAL(18,2) NOT NULL",
                "service_net_amount DECIMAL(18,2) NOT NULL",
                "service_tax_amount DECIMAL(18,2) NOT NULL",
                "company_loss_cost DECIMAL(18,2) NOT NULL",
                "vendor_loss_deduction DECIMAL(18,2) NOT NULL",
                "adjustment_amount DECIMAL(18,2) NOT NULL",
                "payable_amount DECIMAL(18,2) NOT NULL",
                "request_id VARCHAR(100) NULL",
                "confirmed_by BIGINT NULL",
                "confirmed_at DATETIME NULL",
                "reverse_request_id VARCHAR(100) NULL",
                "reversed_by BIGINT NULL",
                "reversed_at DATETIME NULL",
                "reverse_reason VARCHAR(500) NULL",
                "remark VARCHAR(500) NULL"));
        specs.put("project_outsourcing_reconciliation_charge", specs(
                "reconciliation_id BIGINT NOT NULL",
                "charge_type VARCHAR(32) NOT NULL",
                "order_item_id BIGINT NULL",
                "loss_id BIGINT NULL",
                "settlement_basis VARCHAR(32) NULL",
                "quantity DECIMAL(18,4) NULL",
                "tax_included_unit_price DECIMAL(18,2) NULL",
                "tax_rate DECIMAL(8,4) NULL",
                "gross_amount DECIMAL(18,2) NOT NULL",
                "net_amount DECIMAL(18,2) NOT NULL",
                "tax_amount DECIMAL(18,2) NOT NULL",
                "remark VARCHAR(500) NULL"));
        specs.put("project_outsourcing_reconciliation_loss", specs(
                "reconciliation_id BIGINT NOT NULL",
                "order_item_id BIGINT NOT NULL",
                "quantity DECIMAL(18,4) NOT NULL",
                "responsibility VARCHAR(32) NOT NULL",
                "reason VARCHAR(500) NOT NULL",
                "unit_cost DECIMAL(18,2) NOT NULL",
                "amount DECIMAL(18,2) NOT NULL"));
        specs.put("project_outsourcing_reconciliation_cancel_snapshot", specs(
                "reconciliation_id BIGINT NOT NULL",
                "order_item_id BIGINT NOT NULL",
                "cancelled_quantity_before DECIMAL(18,4) NOT NULL",
                "cancelled_quantity_delta DECIMAL(18,4) NOT NULL"));
        specs.put("project_outsourcing_command_dedup", specs(
                "request_id VARCHAR(100) NOT NULL",
                "action VARCHAR(64) NOT NULL",
                "business_type VARCHAR(64) NOT NULL",
                "business_id BIGINT NULL",
                "request_hash VARCHAR(64) NOT NULL",
                "status VARCHAR(32) NOT NULL",
                "result_id BIGINT NULL",
                "result_json JSON NULL"));
        return specs;
    }

    private static Map<String, String[]> indexSpecs() {
        Map<String, String[]> specs = new LinkedHashMap<>();
        specs.put("project_outsourcing_vendor", specs(
                "PRIMARY KEY (id)",
                "UNIQUE KEY uk_outsourcing_vendor_code (vendor_code, tenant_id)",
                "KEY idx_outsourcing_vendor_status (status, tenant_id)"));
        specs.put("project_outsourcing_order", specs(
                "PRIMARY KEY (id)",
                "UNIQUE KEY uk_outsourcing_order_no (order_no, tenant_id)",
                "KEY idx_outsourcing_order_project (project_id, tenant_id)",
                "KEY idx_outsourcing_order_plan (plan_approval_id, tenant_id)",
                "KEY idx_outsourcing_order_vendor (vendor_id, tenant_id)",
                "KEY idx_outsourcing_order_status (status, tenant_id)"));
        specs.put("project_outsourcing_order_item", specs(
                "PRIMARY KEY (id)",
                "KEY idx_outsourcing_order_item_order (order_id, tenant_id)",
                "KEY idx_outsourcing_order_item_material (material_id, tenant_id)",
                "KEY idx_outsourcing_order_item_return (return_of_item_id, tenant_id)"));
        specs.put("project_outsourcing_issue", specs(
                "PRIMARY KEY (id)",
                "UNIQUE KEY uk_outsourcing_issue_no (issue_no, tenant_id)",
                "KEY idx_outsourcing_issue_order (order_id, tenant_id)",
                "KEY idx_outsourcing_issue_project (project_id, tenant_id)",
                "KEY idx_outsourcing_issue_status (status, tenant_id)"));
        specs.put("project_outsourcing_issue_item", specs(
                "PRIMARY KEY (id)",
                "KEY idx_outsourcing_issue_item_issue (issue_id, tenant_id)",
                "KEY idx_outsourcing_issue_item_order_item (order_item_id, tenant_id)",
                "KEY idx_outsourcing_issue_item_material (material_id, tenant_id)"));
        specs.put("project_outsourcing_receipt", specs(
                "PRIMARY KEY (id)",
                "UNIQUE KEY uk_outsourcing_receipt_no (receipt_no, tenant_id)",
                "KEY idx_outsourcing_receipt_order (order_id, tenant_id)",
                "KEY idx_outsourcing_receipt_project (project_id, tenant_id)",
                "KEY idx_outsourcing_receipt_status (status, tenant_id)"));
        specs.put("project_outsourcing_receipt_item", specs(
                "PRIMARY KEY (id)",
                "KEY idx_outsourcing_receipt_item_receipt (receipt_id, tenant_id)",
                "KEY idx_outsourcing_receipt_item_order_item (order_item_id, tenant_id)",
                "KEY idx_outsourcing_receipt_item_material (material_id, tenant_id)"));
        specs.put("project_outsourcing_receipt_consumption_mapping", specs(
                "PRIMARY KEY (id)",
                "UNIQUE KEY uk_outsourcing_receipt_consumption_item_sort "
                        + "(output_receipt_item_id, sort_no, tenant_id)",
                "UNIQUE KEY uk_outsourcing_receipt_consumption_item_source "
                        + "(output_receipt_item_id, source_issue_item_id, tenant_id)",
                "KEY idx_outsourcing_receipt_consumption_receipt (receipt_id, tenant_id)",
                "KEY idx_outsourcing_receipt_consumption_source (source_issue_item_id, tenant_id)"));
        specs.put("project_outsourcing_virtual_outflow_allocation", specs(
                "PRIMARY KEY (id)",
                "UNIQUE KEY uk_outsourcing_virtual_allocation "
                        + "(outflow_type, outflow_item_id, source_issue_item_id, tenant_id)",
                "KEY idx_outsourcing_virtual_allocation_outflow (outflow_type, outflow_id, tenant_id)",
                "KEY idx_outsourcing_virtual_allocation_source (source_issue_item_id, tenant_id)"));
        specs.put("project_outsourcing_output_cost_allocation", specs(
                "PRIMARY KEY (id)",
                "UNIQUE KEY uk_outsourcing_output_consumption "
                        + "(consumption_allocation_id, output_receipt_item_id, tenant_id)",
                "KEY idx_outsourcing_output_cost_item (output_receipt_item_id, tenant_id)"));
        specs.put("project_outsourcing_reconciliation", specs(
                "PRIMARY KEY (id)",
                "UNIQUE KEY uk_outsourcing_reconciliation_no (reconciliation_no, tenant_id)",
                "UNIQUE KEY uk_outsourcing_reconciliation_active (tenant_id, order_id, active_slot)",
                "KEY idx_outsourcing_reconciliation_project (project_id, tenant_id)",
                "KEY idx_outsourcing_reconciliation_status (status, tenant_id)"));
        specs.put("project_outsourcing_reconciliation_charge", specs(
                "PRIMARY KEY (id)",
                "KEY idx_outsourcing_reconciliation_charge_parent (reconciliation_id, tenant_id)",
                "KEY idx_outsourcing_reconciliation_charge_item (order_item_id, tenant_id)",
                "KEY idx_outsourcing_reconciliation_charge_loss (loss_id, tenant_id)"));
        specs.put("project_outsourcing_reconciliation_loss", specs(
                "PRIMARY KEY (id)",
                "KEY idx_outsourcing_reconciliation_loss_parent (reconciliation_id, tenant_id)",
                "KEY idx_outsourcing_reconciliation_loss_item (order_item_id, tenant_id)"));
        specs.put("project_outsourcing_reconciliation_cancel_snapshot", specs(
                "PRIMARY KEY (id)",
                "UNIQUE KEY uk_outsourcing_reconciliation_cancel_item "
                        + "(reconciliation_id, order_item_id, tenant_id)",
                "KEY idx_outsourcing_reconciliation_cancel_item (order_item_id, tenant_id)"));
        specs.put("project_outsourcing_command_dedup", specs(
                "PRIMARY KEY (id)",
                "UNIQUE KEY uk_outsourcing_command (tenant_id, request_id, action)",
                "KEY idx_outsourcing_command_business (business_type, business_id, tenant_id)",
                "KEY idx_outsourcing_command_status (status, tenant_id)"));
        return specs;
    }

    private static Path findRepoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        while (current != null) {
            if (Files.exists(current.resolve("db/schema.sql"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repository root");
    }
}
