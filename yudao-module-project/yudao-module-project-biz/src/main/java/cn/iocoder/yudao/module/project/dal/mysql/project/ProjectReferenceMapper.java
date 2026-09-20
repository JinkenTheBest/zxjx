package cn.iocoder.yudao.module.project.dal.mysql.project;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * Queries active project business facts without performing any cascading mutation.
 */
@Mapper
public interface ProjectReferenceMapper {

    default boolean existsByProjectId(Long projectId) {
        Integer reference = selectReference(projectId, TenantContextHolder.getRequiredTenantId());
        return reference != null;
    }

    @Select("SELECT 1 FROM ("
            + "SELECT 1 AS reference_id FROM project_process_task "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_process_handover_review "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_work_report "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_acceptance_record "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_rework_record "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_acceptance_application "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_product_inbound "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_product_outbound "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_stock_balance "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_stock_ledger "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_cost_apply "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_cost_ledger "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_material_requisition "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_progress_record "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_technical_prepare "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_dispatch_history "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_delivery_signoff "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_warranty_case "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_receipt_record "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_plan_approval "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_attachment_record "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_outsourcing_order "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_outsourcing_issue "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_outsourcing_receipt "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_outsourcing_reconciliation "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_base "
            + "WHERE id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "AND contract_id IS NOT NULL "
            + "UNION ALL SELECT 1 FROM project_base "
            + "WHERE tenant_id = #{tenantId} AND deleted = 0 "
            + "AND (parent_project_id = #{projectId} OR source_project_id = #{projectId}) "
            + "UNION ALL SELECT 1 FROM project_ai_analysis_task "
            + "WHERE biz_type = 'project' AND biz_id = #{projectId} "
            + "AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_ai_analysis_result "
            + "WHERE biz_type = 'project' AND biz_id = #{projectId} "
            + "AND tenant_id = #{tenantId} AND deleted = 0 "
            + "UNION ALL SELECT 1 FROM project_ai_feedback "
            + "WHERE biz_type = 'project' AND biz_id = #{projectId} "
            + "AND tenant_id = #{tenantId} AND deleted = 0"
            + ") project_references LIMIT 1")
    Integer selectReference(@Param("projectId") Long projectId, @Param("tenantId") Long tenantId);

}
