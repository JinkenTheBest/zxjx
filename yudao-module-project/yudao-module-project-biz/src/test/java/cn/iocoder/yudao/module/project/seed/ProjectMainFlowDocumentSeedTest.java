package cn.iocoder.yudao.module.project.seed;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards main-flow document dynamic metadata seeds.
 */
class ProjectMainFlowDocumentSeedTest {

    private static final List<String> INBOUND_FIELDS = Arrays.asList("inbound_no", "project_id",
            "delivery_unit", "inbound_date", "warehouse_code", "total_qty", "status");
    private static final List<String> OUTBOUND_FIELDS = Arrays.asList("outbound_no", "project_id",
            "customer_name", "outbound_date", "vehicle_no", "warehouse_code", "total_qty", "signoff_status",
            "status");
    private static final List<DocumentMetadataExpectation> FULL_FLOW_DOCUMENTS = Arrays.asList(
            new DocumentMetadataExpectation("project_technical_prepare", "project_technical_prepare_create",
                    "project_technical_prepare_list", Arrays.asList("prepare_no", "project_id", "status")),
            new DocumentMetadataExpectation("project_dispatch_history", "project_dispatch_history_create",
                    "project_dispatch_history_list", Arrays.asList("project_id", "process_task_id", "action_type")),
            new DocumentMetadataExpectation("project_acceptance_record", "project_acceptance_record_create",
                    "project_acceptance_record_list", Arrays.asList("acceptance_no", "project_id", "batch_qty",
                    "acceptance_type", "source_acceptance_id", "rework_id", "qualified_qty",
                    "unqualified_qty", "status", "result"),
                    Arrays.asList("acceptance_no", "project_id", "batch_qty", "acceptance_type",
                            "source_acceptance_id", "rework_id", "qualified_qty", "unqualified_qty", "status",
                            "result"),
                    Arrays.asList("acceptance_no", "project_id", "batch_qty", "acceptance_type",
                            "qualified_qty", "unqualified_qty", "status", "result")),
            new DocumentMetadataExpectation("project_process_handover_review",
                    "project_process_handover_review_review", "project_process_handover_review_list",
                    Arrays.asList("project_id", "previous_task_id", "next_task_id", "review_round", "status",
                            "submitted_by", "submitted_at", "reviewer_user_id", "reviewed_at", "reject_reason",
                            "attachment_urls", "remark", "review_remark"),
                    Arrays.asList("project_id", "previous_task_id", "next_task_id", "review_round", "status",
                            "reviewer_user_id", "reject_reason", "review_remark"),
                    Arrays.asList("project_id", "previous_task_id", "next_task_id", "review_round", "status",
                            "reviewer_user_id", "submitted_at", "reviewed_at")),
            new DocumentMetadataExpectation("project_product_inbound_item",
                    "project_product_inbound_item_create", "project_product_inbound_item_list",
                    Arrays.asList("inbound_id", "acceptance_record_id", "product_name", "spec_model", "unit",
                            "qty"),
                    Arrays.asList("inbound_id", "acceptance_record_id", "product_name", "spec_model", "unit",
                            "qty"),
                    Arrays.asList("acceptance_record_id", "product_name", "spec_model", "unit", "qty")),
            new DocumentMetadataExpectation("project_contract", "project_contract_create",
                    "project_contract_list", Arrays.asList("contract_no", "attachment_urls", "status", "remark",
                            "custom_data"),
                    Arrays.asList("contract_no", "attachment_urls", "status", "remark", "custom_data"),
                    Arrays.asList("contract_no", "status", "remark")),
            new DocumentMetadataExpectation("project_rework_record", "project_rework_record_create",
                    "project_rework_record_list", Arrays.asList("rework_no", "project_id", "round_no", "status")),
            new DocumentMetadataExpectation("project_stock_balance", "project_stock_balance_create",
                    "project_stock_balance_list", Arrays.asList("material_id", "project_id", "warehouse_code",
                    "current_qty", "available_qty")),
            new DocumentMetadataExpectation("project_delivery_signoff", "project_delivery_signoff_create",
                    "project_delivery_signoff_list", Arrays.asList("signoff_no", "project_id", "outbound_id",
                    "status")),
            new DocumentMetadataExpectation("project_plan_approval", "project_plan_approval_create",
                    "project_plan_approval_list", Arrays.asList("plan_no", "project_id", "plan_type", "status")),
            new DocumentMetadataExpectation("project_attachment_record", "project_attachment_record_create",
                    "project_attachment_record_list", Arrays.asList("object_code", "biz_id", "file_url")),
            new DocumentMetadataExpectation("project_operation_log", "project_operation_log_create",
                    "project_operation_log_list", Arrays.asList("object_code", "biz_id", "action_type",
                    "operate_time")),
            new DocumentMetadataExpectation("project_print_template", "project_print_template_create",
                    "project_print_template_list", Arrays.asList("object_code", "template_code", "template_name",
                    "active_flag"))
    );

    private final Path repoRoot = findRepoRoot();
    private final String seedSql = readFile(repoRoot.resolve("db/seed.sql"));

    @Test
    void shouldSeedProductInboundDynamicMetadata() {
        assertObjectDefSeeded("project_product_inbound");
        INBOUND_FIELDS.forEach(fieldCode -> assertFieldDefSeeded("project_product_inbound", fieldCode));
        assertFormSeeded("project_product_inbound", "project_product_inbound_create");
        INBOUND_FIELDS.forEach(fieldCode -> assertFormFieldSeeded("project_product_inbound_create", fieldCode));
        assertListViewSeeded("project_product_inbound", "project_product_inbound_list");
        INBOUND_FIELDS.forEach(fieldCode -> assertListColumnSeeded("project_product_inbound_list", fieldCode));
    }

    @Test
    void shouldSeedProductOutboundDynamicMetadata() {
        assertObjectDefSeeded("project_product_outbound");
        OUTBOUND_FIELDS.forEach(fieldCode -> assertFieldDefSeeded("project_product_outbound", fieldCode));
        assertFormSeeded("project_product_outbound", "project_product_outbound_create");
        OUTBOUND_FIELDS.forEach(fieldCode -> assertFormFieldSeeded("project_product_outbound_create", fieldCode));
        assertListViewSeeded("project_product_outbound", "project_product_outbound_list");
        OUTBOUND_FIELDS.forEach(fieldCode -> assertListColumnSeeded("project_product_outbound_list", fieldCode));
    }

    @Test
    void shouldSeedAllFullFlowDocumentDynamicMetadata() {
        FULL_FLOW_DOCUMENTS.forEach(expectation -> {
            assertObjectDefSeeded(expectation.objectCode);
            expectation.fieldCodes.forEach(fieldCode -> assertFieldDefSeeded(expectation.objectCode, fieldCode));
            assertFormSeeded(expectation.objectCode, expectation.formCode);
            expectation.formFieldCodes.forEach(fieldCode ->
                    assertFormFieldSeeded(expectation.formCode, fieldCode));
            assertListViewSeeded(expectation.objectCode, expectation.listViewCode);
            expectation.listColumnCodes.forEach(fieldCode ->
                    assertListColumnSeeded(expectation.listViewCode, fieldCode));
        });
    }

    @Test
    void shouldLocalizeProductInboundAndOutboundMetadataToChinese() {
        assertDoesNotContain("Product inbound document");
        assertDoesNotContain("Product outbound document");
        assertDoesNotContain("Inbound number");
        assertDoesNotContain("Outbound number");
        assertDoesNotContain("Enter inbound number");
        assertDoesNotContain("Enter outbound number");
        assertDoesNotContain("Inbound info");
        assertDoesNotContain("Outbound info");

        assertContains("'project_product_inbound', '成品入库单'");
        assertContains("'project_product_outbound', '成品出库/送货单'");
        assertContains("'project_product_inbound_create', 'base', 'inbound_no', 'input', '入库单号'");
        assertContains("'project_product_outbound_create', 'base', 'outbound_no', 'input', '出库单号'");
    }

    @Test
    void shouldKeepContractMetadataFreeOfOrderFinancialAggregates() {
        assertEquals(new LinkedHashSet<>(Arrays.asList("contract_no", "attachment_urls", "status", "remark",
                "custom_data")), extractFieldCodes("project_contract"));
        for (String fieldCode : Arrays.asList("contract_amount", "total_cost_amount", "received_amount",
                "profit_amount", "profit_rate", "income_amount")) {
            assertDoesNotContain("('project_contract', '" + fieldCode + "'");
            assertDoesNotContain("'project_contract_create', 'base', '" + fieldCode + "'");
            assertDoesNotContain("'project_contract_list', '" + fieldCode + "'");
        }
    }

    @Test
    void shouldKeepOneOwningSeedRowForEachRevisedFlowMetadataEntry() {
        Set<String> revisedObjects = new LinkedHashSet<>(Arrays.asList("project_acceptance_record",
                "project_process_handover_review", "project_product_inbound_item", "project_contract"));
        FULL_FLOW_DOCUMENTS.stream()
                .filter(expectation -> revisedObjects.contains(expectation.objectCode))
                .forEach(expectation -> {
                    assertEquals(1, countRowsInInsertBlocks("project_object_def",
                                    Pattern.compile("\\(\\s*'" + Pattern.quote(expectation.objectCode)
                                            + "'\\s*,")),
                            "Duplicate project object seed owner: " + expectation.objectCode);
                    expectation.fieldCodes.forEach(fieldCode -> assertEquals(1,
                            countRowsInInsertBlocks("project_field_def",
                                    Pattern.compile("\\(\\s*'" + Pattern.quote(expectation.objectCode)
                                            + "'\\s*,\\s*'" + Pattern.quote(fieldCode) + "'\\s*,")),
                            "Duplicate project field seed owner: " + expectation.objectCode + "." + fieldCode));
                    assertEquals(1, countRowsInInsertBlocks("project_form_def",
                                    Pattern.compile("\\(\\s*'" + Pattern.quote(expectation.objectCode)
                                            + "'\\s*,\\s*'" + Pattern.quote(expectation.formCode) + "'\\s*,")),
                            "Duplicate project form seed owner: " + expectation.formCode);
                    expectation.formFieldCodes.forEach(fieldCode -> assertEquals(1,
                            countRowsInInsertBlocks("project_form_field_def",
                                    Pattern.compile("'" + Pattern.quote(expectation.formCode)
                                            + "'\\s*(?:AS\\s+`?form_code`?)?\\s*,\\s*'[^']+'"
                                            + "\\s*(?:AS\\s+`?group_code`?)?\\s*,\\s*'"
                                            + Pattern.quote(fieldCode) + "'\\s*(?:AS\\s+`?field_code`?)?")),
                            "Duplicate project form field seed owner: " + expectation.formCode + "."
                                    + fieldCode));
                    assertEquals(1, countRowsInInsertBlocks("project_list_view_def",
                                    Pattern.compile("\\(\\s*'" + Pattern.quote(expectation.objectCode)
                                            + "'\\s*,\\s*'" + Pattern.quote(expectation.listViewCode)
                                            + "'\\s*,")),
                            "Duplicate project list seed owner: " + expectation.listViewCode);
                    expectation.listColumnCodes.forEach(fieldCode -> assertEquals(1,
                            countRowsInInsertBlocks("project_list_column_def",
                                    Pattern.compile("'" + Pattern.quote(expectation.listViewCode)
                                            + "'\\s*(?:AS\\s+`?view_code`?)?\\s*,\\s*'"
                                            + Pattern.quote(fieldCode) + "'\\s*(?:AS\\s+`?field_code`?)?")),
                            "Duplicate project list column seed owner: " + expectation.listViewCode + "."
                                    + fieldCode));
                });
    }

    private int countRowsInInsertBlocks(String tableName, Pattern rowPattern) {
        int count = 0;
        Matcher blocks = Pattern.compile("INSERT INTO `" + Pattern.quote(tableName) + "`.*?;",
                Pattern.DOTALL).matcher(seedSql);
        while (blocks.find()) {
            Matcher rows = rowPattern.matcher(blocks.group());
            while (rows.find()) {
                count++;
            }
        }
        return count;
    }

    private Set<String> extractFieldCodes(String objectCode) {
        Set<String> fieldCodes = new LinkedHashSet<>();
        Matcher blocks = Pattern.compile("INSERT INTO `project_field_def`.*?VALUES(.*?)ON DUPLICATE KEY UPDATE",
                Pattern.DOTALL).matcher(seedSql);
        while (blocks.find()) {
            Matcher rows = Pattern.compile("\\(\\s*'" + Pattern.quote(objectCode)
                    + "'\\s*,\\s*'([^']+)'\\s*,").matcher(blocks.group(1));
            while (rows.find()) {
                fieldCodes.add(rows.group(1));
            }
        }
        return fieldCodes;
    }

    private void assertObjectDefSeeded(String objectCode) {
        assertTrue(Pattern.compile("\\(\\s*'" + Pattern.quote(objectCode) + "'\\s*,").matcher(seedSql).find(),
                "Missing project object seed: " + objectCode);
    }

    private void assertFieldDefSeeded(String objectCode, String fieldCode) {
        assertTrue(Pattern.compile("\\(\\s*'" + Pattern.quote(objectCode) + "'\\s*,\\s*'"
                        + Pattern.quote(fieldCode) + "'\\s*,").matcher(seedSql).find(),
                "Missing project field seed: " + objectCode + "." + fieldCode);
    }

    private void assertFormSeeded(String objectCode, String formCode) {
        assertTrue(Pattern.compile("\\(\\s*'" + Pattern.quote(objectCode) + "'\\s*,\\s*'"
                        + Pattern.quote(formCode) + "'\\s*,").matcher(seedSql).find(),
                "Missing project form seed: " + formCode);
    }

    private void assertFormFieldSeeded(String formCode, String fieldCode) {
        assertTrue(Pattern.compile("'" + Pattern.quote(formCode)
                        + "'\\s*(?:AS\\s+`?form_code`?)?\\s*,\\s*'[^']+'\\s*(?:AS\\s+`?group_code`?)?\\s*,\\s*'"
                        + Pattern.quote(fieldCode) + "'\\s*(?:AS\\s+`?field_code`?)?")
                        .matcher(seedSql).find(),
                "Missing project form field seed: " + formCode + "." + fieldCode);
    }

    private void assertListViewSeeded(String objectCode, String viewCode) {
        assertTrue(Pattern.compile("\\(\\s*'" + Pattern.quote(objectCode) + "'\\s*,\\s*'"
                        + Pattern.quote(viewCode) + "'\\s*,").matcher(seedSql).find(),
                "Missing project list view seed: " + viewCode);
    }

    private void assertListColumnSeeded(String viewCode, String fieldCode) {
        assertTrue(Pattern.compile("'" + Pattern.quote(viewCode)
                        + "'\\s*(?:AS\\s+`?view_code`?)?\\s*,\\s*'"
                        + Pattern.quote(fieldCode) + "'\\s*(?:AS\\s+`?field_code`?)?")
                        .matcher(seedSql).find(),
                "Missing project list column seed: " + viewCode + "." + fieldCode);
    }

    private void assertContains(String text) {
        assertTrue(seedSql.contains(text), "Missing seed text: " + text);
    }

    private void assertDoesNotContain(String text) {
        assertTrue(!seedSql.contains(text), "Seed should not contain untranslated text: " + text);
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

    private static final class DocumentMetadataExpectation {

        private final String objectCode;
        private final String formCode;
        private final String listViewCode;
        private final List<String> fieldCodes;
        private final List<String> formFieldCodes;
        private final List<String> listColumnCodes;

        private DocumentMetadataExpectation(String objectCode, String formCode, String listViewCode,
                List<String> fieldCodes) {
            this(objectCode, formCode, listViewCode, fieldCodes, fieldCodes, fieldCodes);
        }

        private DocumentMetadataExpectation(String objectCode, String formCode, String listViewCode,
                List<String> fieldCodes, List<String> formFieldCodes, List<String> listColumnCodes) {
            this.objectCode = objectCode;
            this.formCode = formCode;
            this.listViewCode = listViewCode;
            this.fieldCodes = fieldCodes;
            this.formFieldCodes = formFieldCodes;
            this.listColumnCodes = listColumnCodes;
        }

    }

}
