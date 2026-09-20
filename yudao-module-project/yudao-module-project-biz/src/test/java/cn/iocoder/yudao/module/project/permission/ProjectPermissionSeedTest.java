package cn.iocoder.yudao.module.project.permission;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards project permission seed data against drifting away from controller permissions.
 */
class ProjectPermissionSeedTest {

    private static final Pattern PRE_AUTHORIZE_PERMISSION =
            Pattern.compile("@ss\\.hasPermission\\('([^']+)'\\)");
    private static final Pattern ROLE_PERMISSION_BINDING = Pattern.compile(
            "'([^']+)'\\s*(?:AS\\s+`?role_code`?)?\\s*,\\s*'([^']+)'"
                    + "\\s*(?:AS\\s+`?permission_code`?)?");

    private final Path repoRoot = findRepoRoot();
    private final String seedSql = readFile(repoRoot.resolve("db/seed.sql"));
    private final String workReportCreateMigrationSql = readFile(repoRoot.resolve(
            "db/project_work_report_create_permission_migration_20260821.sql"));

    @Test
    void shouldSeedProjectBusinessRoles() {
        assertSeededRole("project_leader", 1);
        assertSeededRole("project_prod_admin", 1);
        assertSeededRole("project_dispatcher", 1);
        assertSeededRole("project_workshop_manager", 4);
        assertSeededRole("project_workshop_stat", 3);
        assertSeededRole("project_worker", 5);
        assertSeededRole("project_purchase", 1);
        assertSeededRole("project_finance", 1);
    }

    @Test
    void shouldBindPurchaseAndFinanceToDifferentProjectPermissions() {
        assertRolePermission("project_purchase", "project:approval:query");
        assertRolePermission("project_purchase", "project:approval:update");
        assertRolePermission("project_purchase", "project:material-requisition:query");
        assertRolePermission("project_purchase", "project:material-requisition:update");
        assertNotRolePermission("project_purchase", "project:cost-apply:query");
        assertNotRolePermission("project_purchase", "project:cost-apply:update");

        assertRolePermission("project_finance", "project:approval:query");
        assertRolePermission("project_finance", "project:approval:update");
        assertRolePermission("project_finance", "project:cost-apply:query");
        assertRolePermission("project_finance", "project:cost-apply:update");
        assertNotRolePermission("project_finance", "project:material-requisition:query");
        assertNotRolePermission("project_finance", "project:material-requisition:update");
    }

    @Test
    void shouldBindProjectBasePermissionsToProductionRoles() {
        assertRolePermission("project_leader", "project:base:query");
        assertRolePermission("project_leader", "project:base:create");
        assertRolePermission("project_leader", "project:base:update");
        assertRolePermission("project_leader", "project:base:delete");

        assertRolePermission("project_prod_admin", "project:base:query");
        assertRolePermission("project_prod_admin", "project:base:create");
        assertRolePermission("project_prod_admin", "project:base:update");
        assertRolePermission("project_prod_admin", "project:base:delete");

        assertRolePermission("project_dispatcher", "project:base:query");
        assertRolePermission("project_dispatcher", "project:base:create");
        assertRolePermission("project_dispatcher", "project:base:update");
        assertRolePermission("project_dispatcher", "project:base:delete");

        assertRolePermission("project_workshop_manager", "project:base:query");
        assertRolePermission("project_workshop_stat", "project:base:query");
        assertNotRolePermission("project_purchase", "project:base:update");
        assertNotRolePermission("project_finance", "project:base:update");
    }

    @Test
    void shouldBindConfigQueryToAllProjectRoles() {
        for (String roleCode : Arrays.asList("project_leader", "project_prod_admin", "project_dispatcher",
                "project_workshop_manager", "project_workshop_stat", "project_worker", "project_purchase",
                "project_finance")) {
            assertRolePermission(roleCode, "project:config:query");
        }
    }

    @Test
    void shouldBindGenericAttachmentPermissionsByLeastPrivilege() {
        for (String roleCode : Arrays.asList("project_leader", "project_prod_admin", "project_dispatcher",
                "project_workshop_manager", "project_workshop_stat", "project_worker", "project_purchase",
                "project_finance")) {
            assertRolePermission(roleCode, "project:attachment:query");
        }
        for (String roleCode : Arrays.asList("project_leader", "project_prod_admin", "project_dispatcher")) {
            assertRolePermission(roleCode, "project:attachment:create");
            assertRolePermission(roleCode, "project:attachment:delete");
        }
        assertNotRolePermission("project_workshop_manager", "project:attachment:delete");
        assertRolePermissionLifecycle("project_purchase", "project:attachment:query", 1);
        assertRolePermissionLifecycle("project_purchase", "project:attachment:create", 1);
        assertRolePermissionLifecycle("project_purchase", "project:attachment:delete", 1);
        assertRolePermissionLifecycle("project_finance", "project:attachment:query", 1);
        assertRolePermissionLifecycle("project_finance", "project:attachment:create", 0);
        assertRolePermissionLifecycle("project_finance", "project:attachment:delete", 0);
    }

    @Test
    void shouldBindPrintTemplatePermissionsByLeastPrivilege() {
        for (String permission : Arrays.asList("project:print-template:query",
                "project:print-template:create", "project:print-template:update")) {
            assertRolePermission("project_leader", permission);
            assertRolePermission("project_prod_admin", permission);
        }
        assertRolePermission("project_dispatcher", "project:print-template:query");
        assertRolePermission("project_workshop_manager", "project:print-template:query");
        assertNotRolePermission("project_dispatcher", "project:print-template:update");
        assertNotRolePermission("project_purchase", "project:print-template:create");
        assertNotRolePermission("project_finance", "project:print-template:update");
    }

    @Test
    void shouldBindObjectDefManagementToManagementRolesOnly() {
        for (String permission : Arrays.asList("project:object-def:query",
                "project:object-def:create", "project:object-def:update",
                "project:object-def:delete")) {
            assertRolePermission("project_leader", permission);
            assertRolePermission("project_prod_admin", permission);
        }
        assertNotRolePermission("project_purchase", "project:object-def:update");
        assertNotRolePermission("project_finance", "project:object-def:update");
    }

    @Test
    void shouldBindFieldPermissionManagementToManagementRolesOnly() {
        for (String permission : Arrays.asList("project:field-permission:query",
                "project:field-permission:create", "project:field-permission:update",
                "project:field-permission:delete")) {
            assertRolePermission("project_leader", permission);
            assertRolePermission("project_prod_admin", permission);
        }
        assertNotRolePermission("project_purchase", "project:field-permission:update");
        assertNotRolePermission("project_finance", "project:field-permission:update");
    }

    @Test
    void shouldBindFieldDefManagementToManagementRolesOnly() {
        for (String permission : Arrays.asList("project:field-def:query",
                "project:field-def:create", "project:field-def:update",
                "project:field-def:delete")) {
            assertRolePermission("project_leader", permission);
            assertRolePermission("project_prod_admin", permission);
        }
        assertNotRolePermission("project_purchase", "project:field-def:update");
        assertNotRolePermission("project_finance", "project:field-def:update");
    }

    @Test
    void shouldBindFormDefManagementToManagementRolesOnly() {
        for (String permission : Arrays.asList("project:form-def:query",
                "project:form-def:create", "project:form-def:update",
                "project:form-def:delete")) {
            assertRolePermission("project_leader", permission);
            assertRolePermission("project_prod_admin", permission);
        }
        assertNotRolePermission("project_purchase", "project:form-def:update");
        assertNotRolePermission("project_finance", "project:form-def:update");
    }

    @Test
    void shouldBindFormGroupDefManagementToManagementRolesOnly() {
        for (String permission : Arrays.asList("project:form-group-def:query",
                "project:form-group-def:create", "project:form-group-def:update",
                "project:form-group-def:delete")) {
            assertRolePermission("project_leader", permission);
            assertRolePermission("project_prod_admin", permission);
        }
        assertNotRolePermission("project_purchase", "project:form-group-def:update");
        assertNotRolePermission("project_finance", "project:form-group-def:update");
    }

    @Test
    void shouldBindFormFieldDefManagementToManagementRolesOnly() {
        for (String permission : Arrays.asList("project:form-field-def:query",
                "project:form-field-def:create", "project:form-field-def:update",
                "project:form-field-def:delete")) {
            assertRolePermission("project_leader", permission);
            assertRolePermission("project_prod_admin", permission);
        }
        assertNotRolePermission("project_purchase", "project:form-field-def:update");
        assertNotRolePermission("project_finance", "project:form-field-def:update");
    }

    @Test
    void shouldBindListViewDefManagementToManagementRolesOnly() {
        for (String permission : Arrays.asList("project:list-view-def:query",
                "project:list-view-def:create", "project:list-view-def:update",
                "project:list-view-def:delete")) {
            assertRolePermission("project_leader", permission);
            assertRolePermission("project_prod_admin", permission);
        }
        assertNotRolePermission("project_purchase", "project:list-view-def:update");
        assertNotRolePermission("project_finance", "project:list-view-def:update");
    }

    @Test
    void shouldBindListColumnDefManagementToManagementRolesOnly() {
        for (String permission : Arrays.asList("project:list-column-def:query",
                "project:list-column-def:create", "project:list-column-def:update",
                "project:list-column-def:delete")) {
            assertRolePermission("project_leader", permission);
            assertRolePermission("project_prod_admin", permission);
        }
        assertNotRolePermission("project_purchase", "project:list-column-def:update");
        assertNotRolePermission("project_finance", "project:list-column-def:update");
    }

    @Test
    void shouldBindReportDefManagementToManagementRolesOnly() {
        for (String permission : Arrays.asList("project:report-def:query",
                "project:report-def:create", "project:report-def:update")) {
            assertRolePermission("project_leader", permission);
            assertRolePermission("project_prod_admin", permission);
        }
        assertNotRolePermission("project_purchase", "project:report-def:update");
        assertNotRolePermission("project_finance", "project:report-def:update");
    }

    @Test
    void shouldBindReportQueryToReportRolesOnly() {
        assertRolePermission("project_leader", "project:report:query");
        assertRolePermission("project_prod_admin", "project:report:query");
        assertRolePermission("project_dispatcher", "project:report:query");
        assertNotRolePermission("project_purchase", "project:report:query");
        assertNotRolePermission("project_finance", "project:report:query");
    }

    @Test
    void shouldBindReceiptRecordToManagementAndFinanceRolesOnly() {
        for (String permission : Arrays.asList("project:receipt-record:query",
                "project:receipt-record:create", "project:receipt-record:update",
                "project:receipt-record:delete")) {
            assertRolePermission("project_leader", permission);
            assertRolePermission("project_prod_admin", permission);
            assertRolePermission("project_finance", permission);
        }
        assertNotRolePermission("project_purchase", "project:receipt-record:query");
        assertNotRolePermission("project_workshop_manager", "project:receipt-record:update");
        assertNotRolePermission("project_workshop_stat", "project:receipt-record:update");
    }

    @Test
    void shouldBindLedgerQueryToOperationalRolesOnly() {
        for (String roleCode : Arrays.asList("project_leader", "project_prod_admin",
                "project_dispatcher", "project_finance")) {
            assertRolePermission(roleCode, "project:cost-ledger:query");
        }
        assertNotRolePermission("project_purchase", "project:cost-ledger:query");
        assertNotRolePermission("project_workshop_manager", "project:cost-ledger:query");

        for (String roleCode : Arrays.asList("project_leader", "project_prod_admin",
                "project_dispatcher", "project_workshop_manager", "project_workshop_stat",
                "project_purchase")) {
            assertRolePermission(roleCode, "project:stock-ledger:query");
        }
        assertNotRolePermission("project_finance", "project:stock-ledger:query");
    }

    @Test
    void shouldBindProcessAndProgressPermissionsToOperationalRolesOnly() {
        for (String permission : Arrays.asList("project:process-template:query",
                "project:process-template:create", "project:process-template:update",
                "project:process-template:delete")) {
            assertRolePermission("project_leader", permission);
            assertRolePermission("project_prod_admin", permission);
        }
        assertNotRolePermission("project_dispatcher", "project:process-template:update");
        assertNotRolePermission("project_purchase", "project:process-template:query");
        assertNotRolePermission("project_finance", "project:process-template:query");

        for (String permission : Arrays.asList("project:process-task:query",
                "project:process-task:create", "project:process-task:update",
                "project:progress-record:query", "project:progress-record:create")) {
            assertRolePermission("project_leader", permission);
            assertRolePermission("project_prod_admin", permission);
            assertRolePermission("project_dispatcher", permission);
        }
        assertNotRolePermission("project_purchase", "project:process-task:update");
        assertNotRolePermission("project_purchase", "project:progress-record:create");
        assertNotRolePermission("project_finance", "project:process-task:update");
        assertNotRolePermission("project_finance", "project:progress-record:create");
    }

    @Test
    void shouldBindTechnicalPrepareAndDispatchHistoryToOperationalRolesOnly() {
        for (String permission : Arrays.asList("project:technical-prepare:query",
                "project:technical-prepare:create", "project:technical-prepare:update",
                "project:dispatch-history:query")) {
            assertRolePermission("project_leader", permission);
            assertRolePermission("project_prod_admin", permission);
            assertRolePermission("project_dispatcher", permission);
        }
        assertNotRolePermission("project_purchase", "project:technical-prepare:update");
        assertNotRolePermission("project_finance", "project:technical-prepare:update");
        assertNotRolePermission("project_worker", "project:dispatch-history:query");
    }

    @Test
    void shouldBindAcceptanceAndReworkToOperationalRolesOnly() {
        for (String permission : Arrays.asList("project:acceptance-record:query",
                "project:acceptance-record:create", "project:rework-record:query",
                "project:rework-record:update")) {
            assertRolePermission("project_leader", permission);
            assertRolePermission("project_prod_admin", permission);
            assertRolePermission("project_dispatcher", permission);
            assertRolePermission("project_workshop_manager", permission);
        }
        assertNotRolePermission("project_purchase", "project:acceptance-record:create");
        assertNotRolePermission("project_finance", "project:rework-record:update");
        assertNotRolePermission("project_worker", "project:rework-record:query");
    }

    @Test
    void shouldSeedHandoverAndContractPermissionsExactlyOnce() {
        for (String permission : Arrays.asList("project:process-handover:query",
                "project:process-handover:update",
                "project:contract:query", "project:contract:create", "project:contract:update",
                "project:contract:void", "project:contract:bind", "project:contract:unbind",
                "project:contract:transfer")) {
            assertEquals(1, countSystemMenuPermission(permission),
                    "Permission must be seeded exactly once: " + permission);
        }

        for (String roleCode : Arrays.asList("project_leader", "project_prod_admin",
                "project_dispatcher", "project_workshop_manager", "project_worker")) {
            assertRolePermission(roleCode, "project:process-handover:query");
            assertRolePermission(roleCode, "project:process-handover:update");
        }
        for (String permission : Arrays.asList("project:contract:query", "project:contract:create",
                "project:contract:update", "project:contract:void", "project:contract:bind",
                "project:contract:unbind", "project:contract:transfer")) {
            assertRolePermission("project_leader", permission);
            assertRolePermission("project_prod_admin", permission);
        }
        for (String permission : Arrays.asList("project:contract:query", "project:contract:bind",
                "project:contract:unbind", "project:contract:transfer")) {
            assertRolePermission("project_dispatcher", permission);
        }
        assertNotRolePermission("project_finance", "project:contract:bind");
        assertNotRolePermission("project_purchase", "project:contract:update");
    }

    @Test
    void shouldBindWorkReportQueryToProductionRolesOnly() {
        for (String roleCode : Arrays.asList("project_leader", "project_prod_admin",
                "project_dispatcher", "project_workshop_manager", "project_workshop_stat")) {
            assertRolePermission(roleCode, "project:work-report:query");
        }
        assertNotRolePermission("project_worker", "project:work-report:query");
        assertNotRolePermission("project_purchase", "project:work-report:query");
        assertNotRolePermission("project_finance", "project:work-report:query");
    }

    @Test
    void shouldSeedAndRestoreWorkReportCreateForProductionRolesOnly() {
        assertRecoverableSystemMenuPermission("project:work-report:create");
        for (String roleCode : Arrays.asList("project_leader", "project_prod_admin",
                "project_dispatcher", "project_workshop_manager", "project_workshop_stat")) {
            assertRolePermissionLifecycle(roleCode, "project:work-report:create", 1);
        }
        assertNotRolePermission("project_worker", "project:work-report:create");
        assertNotRolePermission("project_purchase", "project:work-report:create");
        assertNotRolePermission("project_finance", "project:work-report:create");
    }

    @Test
    void shouldWireWorkReportCreatePermissionMigrationAsIdempotentUpgrade() {
        assertEquals(1, countExactMigrationSource("project_work_report_create_permission_migration_20260821.sql"));
        assertTrue(workReportCreateMigrationSql.contains("WHERE NOT EXISTS"));
        assertTrue(workReportCreateMigrationSql.contains("permission` = 'project:work-report:create'"));
        assertTrue(workReportCreateMigrationSql.contains("`deleted` = b'0'"));
        assertTrue(workReportCreateMigrationSql.contains("r.`code` IN"));
    }

    @Test
    void shouldBindMaterialPermissionsToInventoryRolesOnly() {
        for (String roleCode : Arrays.asList("project_leader", "project_prod_admin",
                "project_dispatcher", "project_workshop_manager", "project_workshop_stat",
                "project_purchase")) {
            assertRolePermission(roleCode, "project:material:query");
        }
        assertNotRolePermission("project_finance", "project:material:query");

        for (String permission : Arrays.asList("project:material:create",
                "project:material:update", "project:material:delete")) {
            assertRolePermission("project_leader", permission);
            assertRolePermission("project_prod_admin", permission);
            assertRolePermission("project_dispatcher", permission);
        }
        assertNotRolePermission("project_workshop_manager", "project:material:update");
        assertNotRolePermission("project_purchase", "project:material:update");
        assertNotRolePermission("project_finance", "project:material:update");
    }

    @Test
    void shouldBindProductInboundOutboundToProductionRolesOnly() {
        for (String permission : Arrays.asList("project:product-inbound:query",
                "project:product-inbound:create", "project:product-inbound:update",
                "project:product-inbound:delete", "project:product-outbound:query",
                "project:product-outbound:create", "project:product-outbound:update",
                "project:product-outbound:delete")) {
            assertRolePermission("project_leader", permission);
            assertRolePermission("project_prod_admin", permission);
            assertRolePermission("project_dispatcher", permission);
        }
        assertRolePermission("project_workshop_manager", "project:product-inbound:query");
        assertRolePermission("project_workshop_manager", "project:product-outbound:query");
        assertRolePermission("project_workshop_stat", "project:product-inbound:query");
        assertRolePermission("project_workshop_stat", "project:product-outbound:query");
        assertNotRolePermission("project_workshop_manager", "project:product-inbound:update");
        assertNotRolePermission("project_workshop_stat", "project:product-outbound:update");
        assertNotRolePermission("project_purchase", "project:product-inbound:query");
        assertNotRolePermission("project_finance", "project:product-outbound:query");
    }

    @Test
    void shouldBindOperationLogQueryToManagementRolesOnly() {
        String permission = "project:operation-log:query";
        assertRecoverableSystemMenuPermission(permission);
        for (String roleCode : Arrays.asList("project_leader", "project_prod_admin", "project_dispatcher")) {
            assertRolePermissionLifecycle(roleCode, permission, 1);
        }
        for (String roleCode : Arrays.asList("project_workshop_manager", "project_workshop_stat",
                "project_worker", "project_purchase", "project_finance")) {
            assertNotRolePermission(roleCode, permission);
        }
    }

    @Test
    void shouldBindAiPermissionsToManagementRolesOnly() {
        assertRolePermission("project_leader", "project:ai:query");
        assertRolePermission("project_leader", "project:ai:analyze");
        assertRolePermission("project_leader", "project:ai:feedback");
        assertRolePermission("project_prod_admin", "project:ai:query");
        assertRolePermission("project_prod_admin", "project:ai:analyze");
        assertRolePermission("project_prod_admin", "project:ai:feedback");
        assertRolePermission("project_leader", "project:ai-rule:query");
        assertRolePermission("project_leader", "project:ai-rule:create");
        assertRolePermission("project_leader", "project:ai-rule:update");
        assertRolePermission("project_leader", "project:ai-rule:delete");
        assertRolePermission("project_prod_admin", "project:ai-rule:query");
        assertRolePermission("project_prod_admin", "project:ai-rule:create");
        assertRolePermission("project_prod_admin", "project:ai-rule:update");
        assertRolePermission("project_prod_admin", "project:ai-rule:delete");
        assertNotRolePermission("project_purchase", "project:ai:analyze");
        assertNotRolePermission("project_purchase", "project:ai:feedback");
        assertNotRolePermission("project_purchase", "project:ai-rule:update");
        assertNotRolePermission("project_purchase", "project:ai-rule:delete");
        assertNotRolePermission("project_finance", "project:ai:analyze");
        assertNotRolePermission("project_finance", "project:ai:feedback");
        assertNotRolePermission("project_finance", "project:ai-rule:update");
        assertNotRolePermission("project_finance", "project:ai-rule:delete");
    }

    @Test
    void shouldSeedEveryControllerPermission() throws IOException {
        Set<String> controllerPermissions = new LinkedHashSet<>();
        Path controllerRoot = repoRoot.resolve(
                "yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin");
        Files.walk(controllerRoot)
                .filter(path -> path.toString().endsWith(".java"))
                .map(this::readFile)
                .forEach(source -> {
                    Matcher matcher = PRE_AUTHORIZE_PERMISSION.matcher(source);
                    while (matcher.find()) {
                        controllerPermissions.add(matcher.group(1));
                    }
                });

        for (String permission : controllerPermissions) {
            assertTrue(containsSystemMenuPermission(permission),
                    "Missing system_menu seed for controller permission: " + permission);
        }
    }

    @Test
    void shouldNotRepeatRolePermissionBindings() {
        extractInsertedRolePermissionBindings();
        extractRestoredRolePermissionBindings();
    }

    @Test
    void shouldRestoreEveryInsertedRolePermissionBinding() {
        assertEquals(extractInsertedRolePermissionBindings(), extractRestoredRolePermissionBindings(),
                "Role permission restore bindings must match insert bindings");
    }

    private Set<String> extractInsertedRolePermissionBindings() {
        String startMarker = "-- Role-menu bindings are the only permitted N:N relation for permissions.";
        int markerIndex = seedSql.indexOf(startMarker);
        int startIndex = seedSql.indexOf("FROM (", markerIndex);
        int endIndex = seedSql.indexOf(") x", startIndex);
        return extractRolePermissionBindings(startIndex, endIndex, "insert");
    }

    private Set<String> extractRestoredRolePermissionBindings() {
        int insertStartIndex = seedSql.indexOf(
                "-- Role-menu bindings are the only permitted N:N relation for permissions.");
        int insertEndIndex = seedSql.indexOf(") x", insertStartIndex);
        int updateIndex = seedSql.indexOf("UPDATE `system_role_menu` rm", insertEndIndex);
        int startIndex = seedSql.indexOf("JOIN (", updateIndex);
        int endIndex = seedSql.indexOf(") x ON x.`role_code` = r.`code`", startIndex);
        return extractRolePermissionBindings(startIndex, endIndex, "restore");
    }

    private Set<String> extractRolePermissionBindings(int startIndex, int endIndex, String blockName) {
        assertTrue(startIndex >= 0 && endIndex > startIndex,
                "Cannot locate role permission " + blockName + " block");
        Matcher matcher = ROLE_PERMISSION_BINDING.matcher(seedSql.substring(startIndex, endIndex));
        Set<String> bindings = new LinkedHashSet<>();
        while (matcher.find()) {
            String binding = matcher.group(1) + " -> " + matcher.group(2);
            assertTrue(bindings.add(binding), "Duplicate role permission " + blockName + " binding: " + binding);
        }
        return bindings;
    }

    private void assertSeededRole(String roleCode, int dataScope) {
        assertTrue(seedSql.contains("'" + roleCode + "'"), "Missing project role: " + roleCode);
        assertTrue(containsRoleDataScope(roleCode, dataScope),
                "Unexpected data scope for role: " + roleCode);
    }

    private void assertRolePermission(String roleCode, String permission) {
        assertTrue(containsRolePermission(roleCode, permission),
                "Missing role permission binding: " + roleCode + " -> " + permission);
    }

    private void assertNotRolePermission(String roleCode, String permission) {
        assertFalse(containsRolePermission(roleCode, permission),
                "Unexpected role permission binding: " + roleCode + " -> " + permission);
    }

    private void assertRolePermissionLifecycle(String roleCode, String permission, int expectedCount) {
        assertEquals(expectedCount, countRolePermissionBindings(
                        "(?is)INSERT\\s+INTO\\s+`system_role_menu`\\s*.*?;", roleCode, permission),
                "Unexpected inserted role permission count: " + roleCode + " -> " + permission);
        assertEquals(expectedCount, countRolePermissionBindings(
                        "(?is)UPDATE\\s+`system_role_menu`\\s+rm\\b.*?;", roleCode, permission),
                "Unexpected restored role permission count: " + roleCode + " -> " + permission);
    }

    private void assertRecoverableSystemMenuPermission(String permission) {
        assertEquals(1, countSystemMenuPermission(permission),
                "System menu permission must be seeded exactly once: " + permission);
        assertTrue(Pattern.compile("(?is)INSERT\\s+INTO\\s+`system_menu`\\s*[^;]*'"
                        + Pattern.quote(permission)
                        + "'[^;]*ON\\s+DUPLICATE\\s+KEY\\s+UPDATE[^;]*`deleted`\\s*=\\s*b'0'\\s*;")
                        .matcher(seedSql).find(),
                "System menu permission must restore soft-deleted rows: " + permission);
    }

    private int countRolePermissionBindings(String statementPattern, String roleCode, String permission) {
        Matcher statements = Pattern.compile(statementPattern).matcher(seedSql);
        int count = 0;
        while (statements.find()) {
            Matcher bindings = ROLE_PERMISSION_BINDING.matcher(statements.group());
            while (bindings.find()) {
                if (roleCode.equals(bindings.group(1)) && permission.equals(bindings.group(2))) {
                    count++;
                }
            }
        }
        return count;
    }

    private boolean containsRoleDataScope(String roleCode, int dataScope) {
        return Pattern.compile("'" + Pattern.quote(roleCode) + "'\\s*(?:AS\\s+`?role_code`?)?\\s*,\\s*"
                + dataScope + "\\s*(?:AS\\s+`?data_scope`?)?").matcher(seedSql).find();
    }

    private boolean containsRolePermission(String roleCode, String permission) {
        return Pattern.compile("'" + Pattern.quote(roleCode) + "'\\s*(?:AS\\s+`?role_code`?)?\\s*,\\s*'"
                + Pattern.quote(permission) + "'\\s*(?:AS\\s+`?permission_code`?)?").matcher(seedSql).find();
    }

    private boolean containsSystemMenuPermission(String permission) {
        if (countSystemMenuPermission(permission) > 0) {
            return true;
        }
        return Pattern.compile("(?:SELECT|UNION\\s+ALL\\s+SELECT)\\s+\\d+\\s*,\\s*'[^']*'\\s*,\\s*'"
                + Pattern.quote(permission) + "'\\s*,", Pattern.CASE_INSENSITIVE).matcher(seedSql).find();
    }

    private int countSystemMenuPermission(String permission) {
        Matcher matcher = Pattern.compile("\\(\\s*\\d+\\s*,\\s*'[^']*'\\s*,\\s*'"
                + Pattern.quote(permission) + "'\\s*,").matcher(seedSql);
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    private int countExactMigrationSource(String migrationFileName) {
        Matcher matcher = Pattern.compile("(?m)^SOURCE /migration/"
                + Pattern.quote(migrationFileName) + ";$").matcher(
                readFile(repoRoot.resolve("db/project_database_migrations.sql")));
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    private static Path findRepoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (Path path : Arrays.asList(current, current.getParent(), current.getParent().getParent())) {
            if (path != null && Files.exists(path.resolve("db/seed.sql"))) {
                return path;
            }
        }
        throw new IllegalStateException("Cannot locate repository root from " + current);
    }

    private String readFile(Path path) {
        try {
            return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read " + path, ex);
        }
    }

}
