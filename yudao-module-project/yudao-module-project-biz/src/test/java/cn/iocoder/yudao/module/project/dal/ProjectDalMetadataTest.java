package cn.iocoder.yudao.module.project.dal;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.ProjectTenantDO;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Checks the project DAL slice against db/schema.sql.
 */
class ProjectDalMetadataTest {

    private final Path repoRoot = findRepoRoot();
    private final String schemaSql = readFile(repoRoot.resolve("db/schema.sql"));

    @Test
    void shouldMapCoreDataObjectsToSchemaTables() {
        assertAll(
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectObjectDefDO",
                        "project_object_def"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldDefDO",
                        "project_field_def"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO",
                        "project_base")
        );
    }

    @Test
    void shouldMapConfigDataObjectsToSchemaTables() {
        assertAll(
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormDefDO",
                        "project_form_def"),
                () -> assertTenantAwareTable("cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormGroupDefDO",
                        "project_form_group_def"),
                () -> assertTenantAwareTable("cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormFieldDefDO",
                        "project_form_field_def"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListViewDefDO",
                        "project_list_view_def"),
                () -> assertTenantAwareTable("cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListColumnDefDO",
                        "project_list_column_def"),
                () -> assertTenantAwareTable("cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectCustomIndexDO",
                        "project_custom_index"),
                () -> assertTenantAwareTable("cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldPermissionDO",
                        "project_field_permission")
        );
    }

    @Test
    void shouldMapBusinessDataObjectsToSchemaTables() {
        assertAll(
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO",
                        "project_cost_apply"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO",
                        "project_cost_ledger"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO",
                        "project_material"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO",
                        "project_material_requisition"),
                () -> assertTenantAwareTable("cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO",
                        "project_material_requisition_item"),
                () -> assertTenantAwareTable("cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO",
                        "project_stock_ledger"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO",
                        "project_product_inbound"),
                () -> assertTenantAwareTable("cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO",
                        "project_product_inbound_item"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO",
                        "project_product_outbound"),
                () -> assertTenantAwareTable("cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundItemDO",
                        "project_product_outbound_item"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.receipt.ProjectReceiptRecordDO",
                        "project_receipt_record"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO",
                        "project_ai_analysis_task"),
                () -> assertTenantAwareTable("cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisResultDO",
                        "project_ai_analysis_result"),
                () -> assertTenantAwareTable("cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiFeedbackDO",
                        "project_ai_feedback"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiRuleDefDO",
                        "project_ai_rule_def")
        );
    }

    @Test
    void shouldMapProcessDataObjectsToSchemaTables() {
        assertAll(
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateDO",
                        "project_process_template"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateItemDO",
                        "project_process_template_item"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO",
                        "project_process_task")
        );
    }

    @Test
    void shouldMapProgressDataObjectsToSchemaTables() {
        assertAll(
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.progress.ProjectProgressRecordDO",
                        "project_progress_record")
        );
    }

    @Test
    void shouldMapReportDataObjectsToSchemaTables() {
        assertAll(
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO",
                        "project_work_report")
        );
    }

    @Test
    void shouldMapFullFlowDataObjectsToSchemaTables() {
        assertAll(
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.technical.ProjectTechnicalPrepareDO",
                        "project_technical_prepare"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.dispatch.ProjectDispatchHistoryDO",
                        "project_dispatch_history"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO",
                        "project_acceptance_record"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO",
                        "project_rework_record"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBalanceDO",
                        "project_stock_balance"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.delivery.ProjectDeliverySignoffDO",
                        "project_delivery_signoff"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO",
                        "project_plan_approval"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.attachment.ProjectAttachmentRecordDO",
                        "project_attachment_record"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO",
                        "project_operation_log"),
                () -> assertTenantTable("cn.iocoder.yudao.module.project.dal.dataobject.print.ProjectPrintTemplateDO",
                        "project_print_template")
        );
    }

    @Test
    void shouldGiveFullFlowTablesTenantAuditAndLogicalDeleteColumns() {
        assertAll(
                () -> assertTenantAuditAndLogicalDeleteColumns("project_technical_prepare"),
                () -> assertTenantAuditAndLogicalDeleteColumns("project_dispatch_history"),
                () -> assertTenantAuditAndLogicalDeleteColumns("project_acceptance_record"),
                () -> assertTenantAuditAndLogicalDeleteColumns("project_rework_record"),
                () -> assertTenantAuditAndLogicalDeleteColumns("project_stock_balance"),
                () -> assertTenantAuditAndLogicalDeleteColumns("project_delivery_signoff"),
                () -> assertTenantAuditAndLogicalDeleteColumns("project_plan_approval"),
                () -> assertTenantAuditAndLogicalDeleteColumns("project_attachment_record"),
                () -> assertTenantAuditAndLogicalDeleteColumns("project_operation_log"),
                () -> assertTenantAuditAndLogicalDeleteColumns("project_print_template")
        );
    }

    @Test
    void shouldIncludeFullFlowBaselineColumns() {
        assertAll(
                () -> assertSchemaTableHasColumns("project_base",
                        "contact_no VARCHAR(64)",
                        "order_date DATE",
                        "product_name VARCHAR(200)",
                        "parent_project_id BIGINT"),
                () -> assertSchemaTableHasColumns("project_product_inbound",
                        "warehouse_code VARCHAR(64)",
                        "total_qty DECIMAL(18,4)",
                        "confirm_user_id BIGINT",
                        "confirm_time DATETIME",
                        "idempotency_key VARCHAR(100)",
                        "reverse_source_id BIGINT"),
                () -> assertSchemaTableHasColumns("project_product_outbound",
                        "warehouse_code VARCHAR(64)",
                        "total_qty DECIMAL(18,4)",
                        "confirm_user_id BIGINT",
                        "confirm_time DATETIME",
                        "idempotency_key VARCHAR(100)",
                        "reverse_source_id BIGINT",
                        "signoff_status VARCHAR(50)"),
                () -> assertSchemaTableHasColumns("project_stock_ledger",
                        "direction VARCHAR(20)",
                        "warehouse_code VARCHAR(64)",
                        "biz_no VARCHAR(64)",
                        "idempotency_key VARCHAR(100)",
                        "reverse_flag TINYINT(1)",
                        "reverse_source_id BIGINT"),
                () -> assertSchemaTableHasColumns("project_cost_ledger",
                        "UNIQUE KEY uk_cost_ledger_source")
        );
    }

    @Test
    void shouldKeepPrintTemplateVersionHistoryInactiveByDefault() {
        String tableSql = findTableDdl("project_print_template");
        assertAll(
                () -> assertTrue(tableSql.contains("active_flag TINYINT(1) NOT NULL DEFAULT 0")),
                () -> assertTrue(tableSql.contains(
                        "UNIQUE KEY uk_print_template_version (object_code, template_code, version, tenant_id)")),
                () -> assertFalse(tableSql.contains(
                        "UNIQUE KEY uk_print_template_code (template_code, tenant_id)"))
        );
    }

    @Test
    void shouldExposeOptionalPlanApprovalAssociationOnApplicableApplications() {
        assertAll(
                () -> assertJavaField(
                        "cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO",
                        "planApprovalId", Long.class),
                () -> assertJavaField(
                        "cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO",
                        "planApprovalId", Long.class),
                () -> assertSchemaTableHasColumns("project_cost_apply", "plan_approval_id BIGINT NULL"),
                () -> assertSchemaTableHasColumns("project_material_requisition", "plan_approval_id BIGINT NULL")
        );
    }

    @Test
    void shouldMapRevisedFlowDataObjectsAndMappers() {
        assertAll(
                () -> assertTenantTable(
                        "cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessHandoverReviewDO",
                        "project_process_handover_review"),
                () -> assertTenantTable(
                        "cn.iocoder.yudao.module.project.dal.dataobject.contract.ProjectContractDO",
                        "project_contract"),
                () -> assertMapper(
                        "cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessHandoverReviewMapper"),
                () -> assertMapper(
                        "cn.iocoder.yudao.module.project.dal.mysql.contract.ProjectContractMapper")
        );
    }

    @Test
    void shouldGiveRevisedFlowTablesTenantAuditAndLogicalDeleteColumns() {
        assertAll(
                () -> assertTenantAuditAndLogicalDeleteColumns("project_process_handover_review"),
                () -> assertTenantAuditAndLogicalDeleteColumns("project_contract")
        );
    }

    @Test
    void shouldIncludeRevisedFlowSchemaColumnsAndIndexes() {
        assertAll(
                () -> assertExactSchemaTableDefinition("project_process_handover_review",
                        "id BIGINT NOT NULL AUTO_INCREMENT",
                        "project_id BIGINT NOT NULL",
                        "previous_task_id BIGINT NOT NULL",
                        "next_task_id BIGINT NOT NULL",
                        "review_round INT NOT NULL",
                        "status VARCHAR(32) NOT NULL",
                        "submitted_by BIGINT NOT NULL",
                        "submitted_at DATETIME NOT NULL",
                        "reviewer_user_id BIGINT NOT NULL",
                        "reviewed_at DATETIME NULL",
                        "reject_reason VARCHAR(500) NULL",
                        "attachment_urls JSON NULL",
                        "remark VARCHAR(500) NULL",
                        "review_remark VARCHAR(500) NULL",
                        "creator VARCHAR(64) NULL",
                        "create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP",
                        "updater VARCHAR(64) NULL",
                        "update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP",
                        "deleted BIT(1) NOT NULL DEFAULT b'0'",
                        "tenant_id BIGINT NOT NULL DEFAULT 0",
                        "PRIMARY KEY (id)",
                        "UNIQUE KEY uk_process_handover_round (previous_task_id, next_task_id, review_round, tenant_id)",
                        "KEY idx_process_handover_reviewer (reviewer_user_id, status, tenant_id)",
                        "KEY idx_process_handover_next (next_task_id, status, tenant_id)",
                        "KEY idx_process_handover_project (project_id, previous_task_id, tenant_id)"),
                () -> assertExactSchemaTableDefinition("project_contract",
                        "id BIGINT NOT NULL AUTO_INCREMENT",
                        "contract_no VARCHAR(64) NOT NULL",
                        "attachment_urls JSON NULL",
                        "status VARCHAR(32) NOT NULL DEFAULT 'active'",
                        "custom_data JSON NULL",
                        "remark VARCHAR(500) NULL",
                        "creator VARCHAR(64) NULL",
                        "create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP",
                        "updater VARCHAR(64) NULL",
                        "update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP",
                        "deleted BIT(1) NOT NULL DEFAULT b'0'",
                        "tenant_id BIGINT NOT NULL DEFAULT 0",
                        "PRIMARY KEY (id)",
                        "UNIQUE KEY uk_project_contract_no (contract_no, tenant_id)",
                        "KEY idx_project_contract_status (status, tenant_id)"),
                () -> assertSchemaTableHasColumns("project_base",
                        "acceptance_status VARCHAR(32) NOT NULL DEFAULT 'pending'",
                        "contract_id BIGINT NULL",
                        "KEY idx_project_acceptance_status (acceptance_status, tenant_id)",
                        "KEY idx_project_contract (contract_id, tenant_id)"),
                () -> assertSchemaTableHasColumns("project_acceptance_record",
                        "batch_qty DECIMAL(18,4) NOT NULL DEFAULT 0",
                        "acceptance_type VARCHAR(32) NOT NULL DEFAULT 'initial'",
                        "source_acceptance_id BIGINT NULL",
                        "rework_id BIGINT NULL",
                        "KEY idx_acceptance_project_type (project_id, acceptance_type, status, tenant_id)",
                        "KEY idx_acceptance_source (source_acceptance_id, tenant_id)",
                        "KEY idx_acceptance_rework (rework_id, tenant_id)"),
                () -> assertSchemaTableHasColumns("project_product_inbound_item",
                        "acceptance_record_id BIGINT NULL",
                        "KEY idx_product_inbound_item_acceptance (acceptance_record_id, tenant_id)")
        );
    }

    @Test
    void shouldExposeRevisedFlowJavaFields() {
        String handoverClass =
                "cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessHandoverReviewDO";
        String contractClass = "cn.iocoder.yudao.module.project.dal.dataobject.contract.ProjectContractDO";
        assertAll(
                () -> assertJavaField(handoverClass, "projectId", Long.class),
                () -> assertJavaField(handoverClass, "previousTaskId", Long.class),
                () -> assertJavaField(handoverClass, "nextTaskId", Long.class),
                () -> assertJavaField(handoverClass, "reviewRound", Integer.class),
                () -> assertJavaField(handoverClass, "status", String.class),
                () -> assertJavaField(handoverClass, "submittedBy", Long.class),
                () -> assertJavaField(handoverClass, "submittedAt", LocalDateTime.class),
                () -> assertJavaField(handoverClass, "reviewerUserId", Long.class),
                () -> assertJavaField(handoverClass, "reviewedAt", LocalDateTime.class),
                () -> assertJavaField(handoverClass, "rejectReason", String.class),
                () -> assertJavaField(handoverClass, "attachmentUrls", List.class),
                () -> assertJavaField(handoverClass, "remark", String.class),
                () -> assertJavaField(handoverClass, "reviewRemark", String.class),
                () -> assertAutoResultMap(handoverClass),
                () -> assertJacksonTypeHandler(handoverClass, "attachmentUrls"),
                () -> assertJavaField(contractClass, "contractNo", String.class),
                () -> assertJavaField(contractClass, "attachmentUrls", List.class),
                () -> assertJavaField(contractClass, "status", String.class),
                () -> assertJavaField(contractClass, "customData", Map.class),
                () -> assertJavaField(contractClass, "remark", String.class),
                () -> assertAutoResultMap(contractClass),
                () -> assertJacksonTypeHandler(contractClass, "attachmentUrls"),
                () -> assertJacksonTypeHandler(contractClass, "customData"),
                () -> assertJavaField(
                        "cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO",
                        "acceptanceStatus", String.class),
                () -> assertJavaField(
                        "cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO",
                        "contractId", Long.class),
                () -> assertJavaField(
                        "cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO",
                        "batchQty", BigDecimal.class),
                () -> assertJavaField(
                        "cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO",
                        "acceptanceType", String.class),
                () -> assertJavaField(
                        "cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO",
                        "sourceAcceptanceId", Long.class),
                () -> assertJavaField(
                        "cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO",
                        "reworkId", Long.class),
                () -> assertJavaField(
                        "cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO",
                        "acceptanceRecordId", Long.class)
        );
    }

    @Test
    void shouldKeepContractFreeOfOrderFinancialFields() {
        Class<?> contractClass = requireClass(
                "cn.iocoder.yudao.module.project.dal.dataobject.contract.ProjectContractDO");
        assertAll(
                () -> assertNoJavaField(contractClass, "contractAmount"),
                () -> assertNoJavaField(contractClass, "totalCostAmount"),
                () -> assertNoJavaField(contractClass, "receivedAmount"),
                () -> assertNoJavaField(contractClass, "profitAmount"),
                () -> assertNoJavaField(contractClass, "profitRate")
        );
    }

    @Test
    void shouldGiveProjectTenantTablesLogicalDelete() {
        Field deletedField = findField(ProjectTenantDO.class, "deleted");

        assertNotNull(deletedField);
        assertNotNull(deletedField.getAnnotation(TableLogic.class));
        assertAll(
                () -> assertSchemaTableHasDeletedColumn("project_form_group_def"),
                () -> assertSchemaTableHasDeletedColumn("project_form_field_def"),
                () -> assertSchemaTableHasDeletedColumn("project_list_column_def"),
                () -> assertSchemaTableHasDeletedColumn("project_custom_index"),
                () -> assertSchemaTableHasDeletedColumn("project_field_permission"),
                () -> assertSchemaTableHasDeletedColumn("project_material_requisition_item"),
                () -> assertSchemaTableHasDeletedColumn("project_product_inbound_item"),
                () -> assertSchemaTableHasDeletedColumn("project_product_outbound_item")
        );
    }

    @Test
    void shouldExposeCoreMappers() {
        assertAll(
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.config.ProjectObjectDefMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFieldDefMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper")
        );
    }

    @Test
    void shouldExposeConfigMappers() {
        assertAll(
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFormDefMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFormGroupDefMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFormFieldDefMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.config.ProjectListViewDefMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.config.ProjectListColumnDefMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.config.ProjectCustomIndexMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFieldPermissionMapper")
        );
    }

    @Test
    void shouldExposeBusinessMappers() {
        assertAll(
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionItemMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundItemMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundItemMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.receipt.ProjectReceiptRecordMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisTaskMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisResultMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiFeedbackMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiRuleDefMapper")
        );
    }

    @Test
    void shouldExposeProcessMappers() {
        assertAll(
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTemplateMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTemplateItemMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper")
        );
    }

    @Test
    void shouldExposeProgressMappers() {
        assertAll(
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.progress.ProjectProgressRecordMapper")
        );
    }

    @Test
    void shouldExposeReportMappers() {
        assertAll(
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper")
        );
    }

    @Test
    void shouldExposeFullFlowMappers() {
        assertAll(
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.technical.ProjectTechnicalPrepareMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.dispatch.ProjectDispatchHistoryMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBalanceMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.delivery.ProjectDeliverySignoffMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.attachment.ProjectAttachmentRecordMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper"),
                () -> assertMapper("cn.iocoder.yudao.module.project.dal.mysql.print.ProjectPrintTemplateMapper")
        );
    }

    private void assertTenantTable(String className, String tableName) {
        Class<?> dataObjectClass = requireClass(className);
        assertTrue(TenantBaseDO.class.isAssignableFrom(dataObjectClass));
        assertTableName(dataObjectClass, tableName);
    }

    private void assertTenantAwareTable(String className, String tableName) {
        Class<?> dataObjectClass = requireClass(className);
        assertTrue(ProjectTenantDO.class.isAssignableFrom(dataObjectClass));
        assertNotNull(findField(dataObjectClass, "tenantId"));
        assertNotNull(findField(dataObjectClass, "deleted"));
        assertTableName(dataObjectClass, tableName);
    }

    private void assertTableName(Class<?> dataObjectClass, String tableName) {
        TableName annotation = dataObjectClass.getAnnotation(TableName.class);
        assertNotNull(annotation);
        assertEquals(tableName, annotation.value());
    }

    private void assertMapper(String className) {
        Class<?> mapperClass = requireClass(className);
        assertTrue(BaseMapperX.class.isAssignableFrom(mapperClass),
                "Mapper must extend BaseMapperX: " + className);
    }

    private void assertJavaField(String className, String fieldName, Class<?> fieldType) {
        Class<?> dataObjectClass = requireClass(className);
        Field field = findField(dataObjectClass, fieldName);
        assertNotNull(field, "Missing Java field: " + className + "." + fieldName);
        assertEquals(fieldType, field.getType(),
                "Unexpected Java field type: " + className + "." + fieldName);
    }

    private void assertNoJavaField(Class<?> type, String fieldName) {
        assertFalse(findField(type, fieldName) != null,
                "Contract must not expose order financial field: " + fieldName);
    }

    private void assertAutoResultMap(String className) {
        Class<?> dataObjectClass = requireClass(className);
        TableName annotation = dataObjectClass.getAnnotation(TableName.class);
        assertNotNull(annotation, "Missing @TableName: " + className);
        assertTrue(annotation.autoResultMap(), "JSON data object must enable autoResultMap: " + className);
    }

    private void assertJacksonTypeHandler(String className, String fieldName) {
        Class<?> dataObjectClass = requireClass(className);
        Field field = findField(dataObjectClass, fieldName);
        assertNotNull(field, "Missing JSON Java field: " + className + "." + fieldName);
        TableField annotation = field.getAnnotation(TableField.class);
        assertNotNull(annotation, "Missing @TableField on JSON field: " + className + "." + fieldName);
        assertEquals(JacksonTypeHandler.class, annotation.typeHandler(),
                "JSON field must use JacksonTypeHandler: " + className + "." + fieldName);
    }

    private Class<?> requireClass(String className) {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException e) {
            fail("Missing Java class: " + className, e);
            return null;
        }
    }

    private void assertSchemaTableHasDeletedColumn(String tableName) {
        String tableDdl = findTableDdl(tableName);
        assertTrue(tableDdl.contains("deleted BIT(1) NOT NULL DEFAULT b'0'"),
                "Table must include logical delete column: " + tableName);
    }

    private void assertSchemaTableHasColumns(String tableName, String... snippets) {
        String tableDdl = findTableDdl(tableName);
        for (String snippet : snippets) {
            assertTrue(tableDdl.contains(snippet),
                    "Table " + tableName + " must include schema snippet: " + snippet);
        }
    }

    private void assertExactSchemaTableDefinition(String tableName, String... expectedLines) {
        String tableDdl = findTableDdl(tableName);
        List<String> actualLines = Arrays.stream(tableDdl.split("\\r?\\n"))
                .map(String::trim)
                .filter(line -> !line.isEmpty())
                .skip(1)
                .map(this::normalizeSchemaDefinitionLine)
                .collect(Collectors.toList());
        assertEquals(Arrays.asList(expectedLines), actualLines,
                "Table must match the complete ordered schema definition: " + tableName);
    }

    private String normalizeSchemaDefinitionLine(String line) {
        String normalized = line.endsWith(",") ? line.substring(0, line.length() - 1) : line;
        return normalized.replaceFirst("\\s+COMMENT\\s+'.*'$", "");
    }

    private void assertTenantAuditAndLogicalDeleteColumns(String tableName) {
        assertSchemaTableHasColumns(tableName,
                "creator VARCHAR(64)",
                "create_time DATETIME",
                "updater VARCHAR(64)",
                "update_time DATETIME",
                "deleted BIT(1) NOT NULL DEFAULT b'0'",
                "tenant_id BIGINT NOT NULL DEFAULT 0");
    }

    private String findTableDdl(String tableName) {
        String createPrefix = "CREATE TABLE IF NOT EXISTS " + tableName + " (";
        int start = schemaSql.indexOf(createPrefix);
        assertTrue(start >= 0, "Missing schema table: " + tableName);
        int end = schemaSql.indexOf(") ENGINE=", start);
        assertTrue(end > start, "Cannot locate end of schema table: " + tableName);
        return schemaSql.substring(start, end);
    }

    private Field findField(Class<?> type, String fieldName) {
        Class<?> current = type;
        while (current != null) {
            try {
                return current.getDeclaredField(fieldName);
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        return null;
    }

    private Path findRepoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        while (current != null) {
            if (Files.exists(current.resolve("db/schema.sql"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repository root with db/schema.sql");
    }

    private String readFile(Path path) {
        try {
            return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read file: " + path, e);
        }
    }

}
