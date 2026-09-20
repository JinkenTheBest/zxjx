package cn.iocoder.yudao.module.project.seed;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards project outsourcing menu, permission, role, and dynamic metadata seeds.
 */
class ProjectOutsourcingSeedTest {

    private static final String SECTION_START = "-- Project outsourcing seed start.";
    private static final String SECTION_END = "-- Project outsourcing seed end.";
    private static final String[] RESOURCES = {"vendor", "order", "issue", "receipt", "reconciliation"};
    private static final Pattern ROLE_PERMISSION_BINDING = Pattern.compile(
            "'([^']+)'\\s*(?:AS\\s+`?role_code`?)?\\s*,\\s*'([^']+)'"
                    + "\\s*(?:AS\\s+`?permission_code`?)?");
    private static final Map<String, Set<String>> EXPECTED_ROLE_PERMISSIONS = expectedRolePermissions();

    private final Path repoRoot = findRepoRoot();
    private final String seedSql = readFile(repoRoot.resolve("db/seed.sql"));

    @Test
    void shouldSeedExactlyTwentyEightOutsourcingPermissions() {
        Set<String> expected = new LinkedHashSet<>();
        addPermissions(expected, "vendor", "query", "create", "update", "delete");
        addPermissions(expected, "order", "query", "create", "update", "delete", "release", "cancel");
        for (String resource : Arrays.asList("issue", "receipt", "reconciliation")) {
            addPermissions(expected, resource, "query", "create", "update", "delete", "confirm", "reverse");
        }

        assertEquals(28, expected.size());
        assertEquals(expected, extractOutsourcingMenuPermissions());
        for (String permission : expected) {
            assertEquals(1, countOccurrences(systemMenuInsert(), "'" + permission + "'"),
                    "Permission must have one owning menu row: " + permission);
        }
    }

    @Test
    void shouldSeedOutsourcingMenuHierarchy() {
        assertContains("7950 AS `id`, '外协管理' AS `name`, '' AS `permission`, 1 AS `type`");
        assertQueryMenu("vendor", 7951);
        assertQueryMenu("order", 7955);
        assertQueryMenu("issue", 7961);
        assertQueryMenu("receipt", 7967);
        assertQueryMenu("reconciliation", 7973);
        assertContains("'project:outsourcing-vendor:create', 3, 10, 7951");
        assertContains("'project:outsourcing-order:release', 3, 40, 7955");
        assertContains("'project:outsourcing-order:cancel', 3, 50, 7955");
        assertContains("'project:outsourcing-issue:confirm', 3, 40, 7961");
        assertContains("'project:outsourcing-receipt:reverse', 3, 50, 7967");
        assertContains("'project:outsourcing-reconciliation:reverse', 3, 50, 7973");
    }

    @Test
    void shouldFailBeforeGrantingRolesWhenReservedMenuIdentityConflicts() {
        String section = outsourcingSection();
        assertTrue(Pattern.compile("(?is)CREATE\\s+PROCEDURE\\s+`project_outsourcing_seed_guard`.*?"
                        + "SIGNAL\\s+SQLSTATE\\s+'45000'.*?outsourcing_menu_identity_conflict")
                        .matcher(section).find(),
                "Reserved outsourcing menu IDs and permissions must have a loud conflict guard");
        assertTrue(section.indexOf("CALL `project_outsourcing_seed_guard`()")
                        < section.indexOf("INSERT INTO `system_menu`"),
                "Menu identity guard must run before outsourcing menu writes and role grants");
    }

    @Test
    void shouldBindOnlyTheRequiredOutsourcingRoleMatrix() {
        assertEquals(EXPECTED_ROLE_PERMISSIONS, extractOutsourcingRolePermissions());
    }

    @Test
    void shouldBindOutsourcingFolderToParticipatingRoles() {
        Set<String> expected = fields("project_purchase", "project_prod_admin", "project_finance",
                "project_leader");
        Set<String> actual = new LinkedHashSet<>();
        Matcher matcher = Pattern.compile("'(project_[^']+)'(?:\\s+AS\\s+`?role_code`?)?")
                .matcher(outsourcingFolderRoleInsert());
        while (matcher.find()) {
            actual.add(matcher.group(1));
        }
        assertEquals(expected, actual);
        String folderRoleInsert = outsourcingFolderRoleInsert();
        assertTrue(folderRoleInsert.contains("m.`name` = '外协管理'"));
        assertTrue(folderRoleInsert.contains("m.`permission` = ''"));
        assertTrue(folderRoleInsert.contains("m.`type` = 1"));
        assertTrue(folderRoleInsert.contains("m.`parent_id` = 7800"));
        assertTrue(folderRoleInsert.contains("m.`deleted` = b'0'"));
    }

    @Test
    void shouldBindCommonPrintAndAttachmentPermissionsForOutsourcingRoles() {
        assertRolePermissionLifecycle("project_purchase", "project:attachment:query", 1);
        assertRolePermissionLifecycle("project_purchase", "project:attachment:create", 1);
        assertRolePermissionLifecycle("project_purchase", "project:attachment:delete", 1);
        assertRolePermission("project_purchase", "project:print-template:query");

        for (String roleCode : Arrays.asList("project_prod_admin", "project_leader")) {
            assertRolePermission(roleCode, "project:attachment:query");
            assertRolePermission(roleCode, "project:print-template:query");
        }
        assertRolePermissionLifecycle("project_finance", "project:attachment:query", 1);
        assertRolePermissionLifecycle("project_finance", "project:attachment:create", 0);
        assertRolePermissionLifecycle("project_finance", "project:attachment:delete", 0);
        assertRolePermission("project_finance", "project:print-template:query");
    }

    @Test
    void shouldSeedOutsourcingFormsAndLists() {
        assertMetadata("vendor",
                fields("vendor_code", "vendor_name", "status", "contact_name", "contact_phone",
                        "tax_number", "default_tax_rate", "remark"),
                fields("vendor_code", "vendor_name", "status", "contact_name", "contact_phone",
                        "default_tax_rate"));
        assertMetadata("order",
                fields("order_no", "project_id", "plan_approval_id", "vendor_id", "order_type",
                        "planned_start_date", "planned_end_date", "status", "remark"),
                fields("order_no", "project_id", "vendor_name_snapshot", "order_type",
                        "planned_start_date", "planned_end_date", "status"));
        assertMetadata("issue",
                fields("issue_no", "order_id", "project_id", "status", "remark"),
                fields("issue_no", "order_id", "project_id", "status", "confirmed_at", "reversed_at"));
        assertMetadata("receipt",
                fields("receipt_no", "order_id", "project_id", "status", "remark"),
                fields("receipt_no", "order_id", "project_id", "status", "confirmed_at", "reversed_at"));
        assertMetadata("reconciliation",
                fields("reconciliation_no", "order_id", "project_id", "service_gross_amount",
                        "service_tax_amount", "company_loss_cost", "vendor_loss_deduction",
                        "adjustment_amount", "payable_amount", "status", "remark"),
                fields("reconciliation_no", "order_id", "project_id", "service_gross_amount",
                        "vendor_loss_deduction", "adjustment_amount", "payable_amount", "status"));
        assertMetadataRowCount("project_form_field_def", "project_outsourcing_[a-z]+_create", 38);
        assertMetadataRowCount("project_list_column_def", "project_outsourcing_[a-z]+_list", 33);
        assertRequiredFormField("project_outsourcing_issue_create", "remark");
        assertRequiredFormField("project_outsourcing_receipt_create", "remark");
        assertRequiredFormField("project_outsourcing_reconciliation_create", "remark");
        assertOptionalFormField("project_outsourcing_reconciliation_create", "adjustment_amount");
    }

    @Test
    void shouldOnlyInsertAbsentOutsourcingRowsAndRestoreRoleBindings() {
        String section = outsourcingSection();
        assertFalse(Pattern.compile("(?i)ON\\s+DUPLICATE\\s+KEY\\s+UPDATE").matcher(section).find(),
                "Outsourcing seed must not overwrite duplicate rows");
        assertFalse(Pattern.compile("(?im)^\\s*(REPLACE|DELETE)\\s").matcher(section).find(),
                "Outsourcing seed must be insert-only");

        Matcher inserts = Pattern.compile("(?is)INSERT\\s+INTO\\s+`[^`]+`.*?;").matcher(section);
        int insertCount = 0;
        while (inserts.find()) {
            insertCount++;
            assertTrue(Pattern.compile("(?i)NOT\\s+EXISTS").matcher(inserts.group()).find(),
                    "Every outsourcing insert must have an absence guard: " + inserts.group());
        }
        assertEquals(8, insertCount, "Unexpected outsourcing seed write surface");

        Matcher updates = Pattern.compile("(?is)UPDATE\\s+`system_role_menu`\\s+rm\\b.*?;")
                .matcher(section);
        int updateCount = 0;
        while (updates.find()) {
            updateCount++;
            assertRolePermissionRecovery(updates.group());
        }
        assertEquals(1, updateCount, "Only the role-permission soft-delete recovery update is allowed");
        assertEquals(1, countMatches("(?im)^\\s*UPDATE\\s+", section),
                "No other outsourcing seed updates are allowed");
    }

    private void assertQueryMenu(String resource, int id) {
        assertTrue(Pattern.compile("(?s)" + id + ".*?'project:outsourcing-" + resource
                        + ":query'\\s*,\\s*2\\s*,\\s*\\d+\\s*,\\s*7950")
                        .matcher(outsourcingSection()).find(),
                "Missing outsourcing query menu: " + resource);
    }

    private void assertMetadata(String resource, Set<String> formFields, Set<String> listFields) {
        String objectCode = "project_outsourcing_" + resource;
        String formCode = objectCode + "_create";
        String viewCode = objectCode + "_list";
        assertTrue(Pattern.compile("'" + objectCode
                        + "'\\s*(?:AS\\s+`?object_code`?)?\\s*,\\s*'" + formCode
                        + "'\\s*(?:AS\\s+`?form_code`?)?")
                        .matcher(seedSql).find(),
                "Missing outsourcing form: " + formCode);
        assertTrue(Pattern.compile("'" + objectCode
                        + "'\\s*(?:AS\\s+`?object_code`?)?\\s*,\\s*'" + viewCode
                        + "'\\s*(?:AS\\s+`?view_code`?)?")
                        .matcher(seedSql).find(),
                "Missing outsourcing list: " + viewCode);
        for (String fieldCode : formFields) {
            assertTrue(Pattern.compile("'" + formCode + "'[^\\r\\n]*'base'[^\\r\\n]*'"
                            + fieldCode + "'").matcher(seedSql).find(),
                    "Missing outsourcing form field: " + formCode + "." + fieldCode);
        }
        for (String fieldCode : listFields) {
            assertTrue(Pattern.compile("'" + viewCode + "'[^\\r\\n]*'" + fieldCode + "'")
                            .matcher(seedSql).find(),
                    "Missing outsourcing list column: " + viewCode + "." + fieldCode);
        }
    }

    private void assertMetadataRowCount(String tableName, String ownerCodePattern, int expected) {
        Matcher insert = Pattern.compile("(?is)INSERT\\s+INTO\\s+`" + tableName + "`.*?;")
                .matcher(outsourcingSection());
        assertTrue(insert.find(), "Missing outsourcing metadata insert: " + tableName);
        String rowPattern = "project_form_field_def".equals(tableName)
                ? "'(" + ownerCodePattern + ")'\\s*(?:AS\\s+`?form_code`?)?\\s*,\\s*'base'"
                    + "\\s*(?:AS\\s+`?group_code`?)?\\s*,\\s*'([^']+)'"
                : "'(" + ownerCodePattern + ")'\\s*(?:AS\\s+`?view_code`?)?\\s*,\\s*'([^']+)'";
        Matcher rows = Pattern.compile(rowPattern, Pattern.CASE_INSENSITIVE).matcher(insert.group());
        Set<String> keys = new LinkedHashSet<>();
        int count = 0;
        while (rows.find()) {
            String ownerCode = rows.group(1);
            String fieldCode = rows.group(2);
            assertTrue(keys.add(ownerCode + ":" + fieldCode),
                    "Duplicate outsourcing metadata row: " + ownerCode + "." + fieldCode);
            count++;
        }
        assertEquals(expected, count, "Unexpected outsourcing metadata row count for " + tableName);
    }

    private void assertRequiredFormField(String formCode, String fieldCode) {
        assertTrue(Pattern.compile("'" + formCode + "'[^\\r\\n]*'base'[^\\r\\n]*'"
                        + fieldCode + "'[^\\r\\n]*,\\s*1\\s*,\\s*0\\s*,\\s*\\d+")
                        .matcher(seedSql).find(),
                "Form field must be required: " + formCode + "." + fieldCode);
    }

    private void assertOptionalFormField(String formCode, String fieldCode) {
        assertTrue(Pattern.compile("'" + formCode + "'[^\\r\\n]*'base'[^\\r\\n]*'"
                        + fieldCode + "'[^\\r\\n]*,\\s*0\\s*,\\s*0\\s*,\\s*\\d+")
                        .matcher(seedSql).find(),
                "Form field must be optional: " + formCode + "." + fieldCode);
    }

    private Set<String> extractOutsourcingMenuPermissions() {
        Set<String> permissions = new LinkedHashSet<>();
        Matcher matcher = Pattern.compile("'((?:project:outsourcing-)[^']+)'").matcher(systemMenuInsert());
        while (matcher.find()) {
            permissions.add(matcher.group(1));
        }
        return permissions;
    }

    private String systemMenuInsert() {
        Matcher matcher = Pattern.compile("(?is)INSERT\\s+INTO\\s+`system_menu`.*?;")
                .matcher(outsourcingSection());
        assertTrue(matcher.find(), "Cannot locate outsourcing system_menu insert");
        return matcher.group();
    }

    private String outsourcingFolderRoleInsert() {
        Matcher matcher = Pattern.compile("(?is)INSERT\\s+INTO\\s+`system_role_menu`.*?"
                        + "JOIN\\s+`system_menu`\\s+m\\s+ON\\s+m\\.`id`\\s*=\\s*7950.*?;")
                .matcher(outsourcingSection());
        assertTrue(matcher.find(), "Cannot locate outsourcing folder role insert");
        return matcher.group();
    }

    private Map<String, Set<String>> extractOutsourcingRolePermissions() {
        Map<String, Set<String>> result = new LinkedHashMap<>();
        Matcher matcher = Pattern.compile("'(project_[^']+)'\\s*(?:AS\\s+`?role_code`?)?\\s*,\\s*'"
                + "(project:outsourcing-[^']+)'\\s*(?:AS\\s+`?permission_code`?)?").matcher(seedSql);
        while (matcher.find()) {
            Set<String> permissions = result.get(matcher.group(1));
            if (permissions == null) {
                permissions = new LinkedHashSet<>();
                result.put(matcher.group(1), permissions);
            }
            assertTrue(permissions.add(matcher.group(2)),
                    "Duplicate outsourcing role binding: " + matcher.group(1) + " -> " + matcher.group(2));
        }
        return result;
    }

    private void assertRolePermission(String roleCode, String permission) {
        assertTrue(Pattern.compile("'" + Pattern.quote(roleCode)
                        + "'\\s*(?:AS\\s+`?role_code`?)?\\s*,\\s*'" + Pattern.quote(permission)
                        + "'\\s*(?:AS\\s+`?permission_code`?)?").matcher(seedSql).find(),
                "Missing role permission binding: " + roleCode + " -> " + permission);
    }

    private void assertRolePermissionLifecycle(String roleCode, String permission, int expectedCount) {
        assertEquals(expectedCount, countRolePermissionBindings(
                        "(?is)INSERT\\s+INTO\\s+`system_role_menu`\\s*.*?;", roleCode, permission),
                "Unexpected inserted role permission count: " + roleCode + " -> " + permission);
        assertEquals(expectedCount, countRolePermissionBindings(
                        "(?is)UPDATE\\s+`system_role_menu`\\s+rm\\b.*?;", roleCode, permission),
                "Unexpected restored role permission count: " + roleCode + " -> " + permission);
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

    private static int countMatches(String pattern, String text) {
        Matcher matcher = Pattern.compile(pattern).matcher(text);
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    private void assertRolePermissionRecovery(String statement) {
        assertTrue(statement.contains("JOIN `system_role` r ON r.`id` = rm.`role_id` AND r.`tenant_id` = 1"));
        assertTrue(statement.contains("JOIN `system_menu` m ON m.`id` = rm.`menu_id`"));
        assertTrue(statement.contains(") x ON x.`role_code` = r.`code` AND x.`permission_code` = m.`permission`"));
        assertTrue(statement.contains("SET rm.`deleted` = b'0',"));
        assertTrue(statement.contains("rm.`updater` = 'system',"));
        assertTrue(statement.contains("rm.`update_time` = CURRENT_TIMESTAMP"));
        assertTrue(statement.contains("WHERE rm.`tenant_id` = 1;"));
    }

    private String outsourcingSection() {
        int start = seedSql.indexOf(SECTION_START);
        int end = seedSql.indexOf(SECTION_END, start);
        assertTrue(start >= 0 && end > start, "Cannot locate project outsourcing seed section");
        return seedSql.substring(start, end + SECTION_END.length());
    }

    private void assertContains(String text) {
        assertTrue(seedSql.contains(text), "Missing seed text: " + text);
    }

    private static Map<String, Set<String>> expectedRolePermissions() {
        Map<String, Set<String>> result = new LinkedHashMap<>();
        Set<String> purchase = new LinkedHashSet<>();
        for (String resource : RESOURCES) {
            addPermissions(purchase, resource, "query", "create", "update", "delete");
        }
        result.put("project_purchase", purchase);

        Set<String> production = new LinkedHashSet<>();
        addPermissions(production, "issue", "query", "confirm", "reverse");
        addPermissions(production, "receipt", "query", "confirm", "reverse");
        result.put("project_prod_admin", production);

        Set<String> finance = new LinkedHashSet<>();
        addPermissions(finance, "reconciliation", "query", "confirm", "reverse");
        result.put("project_finance", finance);

        Set<String> leader = new LinkedHashSet<>();
        addPermissions(leader, "order", "query", "release", "cancel");
        result.put("project_leader", leader);
        return result;
    }

    private static Set<String> fields(String... fieldCodes) {
        return new LinkedHashSet<>(Arrays.asList(fieldCodes));
    }

    private static void addPermissions(Set<String> target, String resource, String... actions) {
        for (String action : actions) {
            target.add("project:outsourcing-" + resource + ":" + action);
        }
    }

    private static int countOccurrences(String text, String value) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(value, index)) >= 0) {
            count++;
            index += value.length();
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
