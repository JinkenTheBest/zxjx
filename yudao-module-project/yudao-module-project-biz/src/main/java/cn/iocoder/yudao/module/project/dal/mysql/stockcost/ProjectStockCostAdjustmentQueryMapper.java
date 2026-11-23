package cn.iocoder.yudao.module.project.dal.mysql.stockcost;

import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchDO;
import cn.iocoder.yudao.module.project.controller.admin.stockcost.vo.*;
import org.apache.ibatis.annotations.*;
import lombok.Data;
import java.time.LocalDateTime;
import java.util.List;

/** 专属对象只读查询，始终显式租户；来源候选保留原采购数据权限。 */
@Mapper
public interface ProjectStockCostAdjustmentQueryMapper {
    String FILTER=" tenant_id=#{tenant} AND deleted=0 <if test='q.adjustmentNo != null and q.adjustmentNo != &quot;&quot;'>AND adjustment_no LIKE CONCAT('%',#{q.adjustmentNo},'%')</if> <if test='q.sourceDocumentNo != null and q.sourceDocumentNo != &quot;&quot;'>AND source_document_no LIKE CONCAT('%',#{q.sourceDocumentNo},'%')</if> <if test='q.warehouseId != null'>AND warehouse_id=#{q.warehouseId}</if> <if test='q.batchId != null'>AND batch_id=#{q.batchId}</if> <if test='q.materialName != null and q.materialName != &quot;&quot;'>AND material_name LIKE CONCAT('%',#{q.materialName},'%')</if> <if test='q.status != null and q.status != &quot;&quot;'>AND status=#{q.status}</if>";
    @Select("<script>SELECT * FROM project_stock_cost_adjustment WHERE "+FILTER+" ORDER BY id DESC LIMIT #{limit} OFFSET #{offset}</script>")
    List<ProjectStockCostAdjustmentDO> page(@Param("tenant") Long tenant,@Param("q") ProjectStockCostAdjustmentPageReqVO q,@Param("offset") long offset,@Param("limit") int limit);
    @Select("<script>SELECT COUNT(*) FROM project_stock_cost_adjustment WHERE "+FILTER+"</script>")
    long count(@Param("tenant") Long tenant,@Param("q") ProjectStockCostAdjustmentPageReqVO q);
    @Select("SELECT * FROM project_stock_cost_adjustment WHERE tenant_id=#{tenant} AND id=#{id} AND deleted=0")
    ProjectStockCostAdjustmentDO find(@Param("tenant") Long tenant,@Param("id") Long id);
    @Select("SELECT * FROM project_stock_cost_adjustment WHERE tenant_id=#{tenant} AND process_instance_id=#{instance} AND deleted=0")
    ProjectStockCostAdjustmentDO byInstance(@Param("tenant") Long tenant,@Param("instance") String instance);
    @Select("SELECT DISTINCT process_definition_key FROM project_stock_cost_adjustment WHERE tenant_id=#{tenant} AND deleted=0 AND process_definition_key IS NOT NULL")
    List<String> processKeys(@Param("tenant") Long tenant);
    @Select("SELECT * FROM project_stock_batch WHERE tenant_id=#{tenant} AND id=#{id} AND deleted=0")
    ProjectStockBatchDO batch(@Param("tenant") Long tenant,@Param("id") Long id);
    @Select("SELECT * FROM project_stock_cost_voucher WHERE tenant_id=#{tenant} AND adjustment_id=#{id} ORDER BY id")
    List<ProjectStockCostVoucherDO> vouchers(@Param("tenant") Long tenant,@Param("id") Long id);
    @Select("SELECT * FROM project_stock_cost_impact WHERE tenant_id=#{tenant} AND adjustment_id=#{id} ORDER BY requisition_id,id")
    List<ProjectStockCostImpactDO> impacts(@Param("tenant") Long tenant,@Param("id") Long id);
    @Select("SELECT project_name FROM project_base WHERE tenant_id=#{tenant} AND id=#{id}")
    String projectName(@Param("tenant") Long tenant,@Param("id") Long id);
    @Select("SELECT id,action_type,action_name,reason,operator_user_id,operate_time,deleted,CAST(before_snapshot AS CHAR) before_json,CAST(after_snapshot AS CHAR) after_json FROM project_operation_log WHERE tenant_id=#{tenant} AND object_code='project_stock_cost_adjustment' AND biz_id=#{id} ORDER BY operate_time,id")
    List<LogRow> logs(@Param("tenant") Long tenant,@Param("id") Long id);
    @Data class LogRow {private Long id,operatorUserId;private String actionType,actionName,reason,beforeJson,afterJson;private LocalDateTime operateTime;private Boolean deleted;}
    String SOURCE=" FROM project_stock_batch b JOIN project_purchase_inbound i ON i.id=b.source_document_id AND i.tenant_id=b.tenant_id JOIN project_purchase_inbound_item d ON d.id=b.source_id AND d.inbound_id=i.id AND d.tenant_id=b.tenant_id WHERE b.tenant_id=#{tenant} AND b.deleted=0 AND i.deleted=0 AND d.deleted=0 AND i.status='confirmed' AND b.source_type='project_purchase_inbound' AND b.warehouse_id=d.warehouse_id AND b.material_id=d.material_id AND b.purchase_plan_item_id=d.plan_item_id AND b.inbound_qty=d.qty AND b.inbound_qty&gt;0 AND (SELECT COUNT(*) FROM project_stock_batch x WHERE x.tenant_id=b.tenant_id AND x.source_type=b.source_type AND x.source_document_id=i.id AND x.source_id=d.id AND x.deleted=0)=1 <if test='q.sourceDocumentNo != null and q.sourceDocumentNo != &quot;&quot;'>AND i.inbound_no LIKE CONCAT('%',#{q.sourceDocumentNo},'%')</if> <if test='q.warehouseId != null'>AND b.warehouse_id=#{q.warehouseId}</if> <if test='q.batchId != null'>AND b.id=#{q.batchId}</if> <if test='q.materialName != null and q.materialName != &quot;&quot;'>AND b.material_name LIKE CONCAT('%',#{q.materialName},'%')</if>";
    @Select("<script>SELECT i.id source_document_id,i.inbound_no source_document_no,d.id source_item_id,b.purchase_plan_item_id,b.id batch_id,b.warehouse_id,b.warehouse_code,b.warehouse_name,b.material_id,b.material_code,b.material_name,b.spec_model,b.unit,b.inbound_qty,b.original_unit_price,b.effective_unit_price current_unit_price,"
            + "COALESCE(b.effective_gross_unit_price,b.effective_unit_price) current_gross_unit_price,b.effective_tax_rate current_tax_rate,b.effective_net_unit_price current_net_unit_price,"
            + "b.price_version current_price_version,b.remaining_qty current_remaining_qty"+SOURCE+" ORDER BY b.id DESC LIMIT #{limit} OFFSET #{offset}</script>")
    List<ProjectStockCostAdjustmentRespVO.Source> sources(@Param("tenant") Long tenant,@Param("q") ProjectStockCostAdjustmentPageReqVO q,@Param("offset") long offset,@Param("limit") int limit);
    @Select("<script>SELECT COUNT(*)"+SOURCE+"</script>")
    long sourceCount(@Param("tenant") Long tenant,@Param("q") ProjectStockCostAdjustmentPageReqVO q);
}
