package cn.iocoder.yudao.module.project.dal.mysql.stockcost;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.ProjectStockCostAdjustmentDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchDO;
import org.apache.ibatis.annotations.*;
import java.util.List;

/** 本域应用持调整单锁串行化操作日志，不对不存在的请求键取间隙锁。 */
@Mapper
public interface ProjectStockCostAdjustmentProcessMapper extends BaseMapperX<ProjectStockCostAdjustmentDO> {
    @Select("SELECT * FROM project_stock_cost_adjustment WHERE tenant_id=#{tenant} AND id=#{id} AND deleted=0 FOR UPDATE")
    ProjectStockCostAdjustmentDO lock(@Param("tenant") Long tenant,@Param("id") Long id);
    @Update("UPDATE project_stock_cost_adjustment SET deleted=1,updater=#{actor},update_time=NOW() WHERE tenant_id=#{tenant} AND id=#{id} AND deleted=0 AND status='draft' AND process_instance_id IS NULL AND submit_time IS NULL")
    int deleteDraft(@Param("tenant") Long tenant,@Param("id") Long id,@Param("actor") String actor);
    @Select("SELECT * FROM project_stock_cost_adjustment WHERE tenant_id=#{tenant} AND request_key=#{key} AND deleted=0")
    ProjectStockCostAdjustmentDO findRequest(@Param("tenant") Long tenant,@Param("key") String key);
    @Select("SELECT * FROM project_stock_cost_adjustment WHERE tenant_id=#{tenant} AND process_instance_id=#{instance} AND deleted=0")
    ProjectStockCostAdjustmentDO findInstance(@Param("tenant") Long tenant,@Param("instance") String instance);
    @Select("SELECT * FROM project_stock_batch WHERE tenant_id=#{tenant} AND source_type='project_purchase_inbound' AND source_document_id=#{document} AND source_id=#{item} AND deleted=0")
    List<ProjectStockBatchDO> sourceBatches(@Param("tenant") Long tenant,@Param("document") Long document,@Param("item") Long item);
    @Select("SELECT * FROM project_stock_batch WHERE tenant_id=#{tenant} AND id=#{id} AND deleted=0 FOR UPDATE")
    ProjectStockBatchDO lockBatch(@Param("tenant") Long tenant,@Param("id") Long id);
    @Select("SELECT * FROM project_stock_batch WHERE tenant_id=#{tenant} AND id=#{id} AND deleted=0")
    ProjectStockBatchDO readBatch(@Param("tenant") Long tenant,@Param("id") Long id);
    @Update("UPDATE project_stock_cost_adjustment SET source_document_id=#{a.sourceDocumentId},source_document_no=#{a.sourceDocumentNo},source_item_id=#{a.sourceItemId},purchase_plan_item_id=#{a.purchasePlanItemId},batch_id=#{a.batchId},"
            + "warehouse_id=#{a.warehouseId},warehouse_code=#{a.warehouseCode},warehouse_name=#{a.warehouseName},material_id=#{a.materialId},material_code=#{a.materialCode,jdbcType=VARCHAR},material_name=#{a.materialName},spec_model=#{a.specModel,jdbcType=VARCHAR},unit=#{a.unit,jdbcType=VARCHAR},"
            + "inbound_qty=#{a.inboundQty},original_unit_price=#{a.originalUnitPrice},target_unit_price=#{a.targetUnitPrice},tax_rate=#{a.taxRate},net_target_unit_price=#{a.netTargetUnitPrice},reason=#{a.reason},updater=#{a.updater},update_time=NOW() WHERE tenant_id=#{tenant} AND id=#{a.id} AND status='draft' AND deleted=0")
    int updateDraftSource(@Param("tenant") Long tenant,@Param("a") ProjectStockCostAdjustmentDO adjustment);
    @Update("UPDATE project_stock_cost_adjustment SET check_round=#{a.checkRound},checked_price_version=#{a.checkedPriceVersion},checked_unit_price=#{a.checkedUnitPrice},checked_gross_unit_price=#{a.checkedGrossUnitPrice},checked_tax_rate=#{a.checkedTaxRate},checked_net_unit_price=#{a.checkedNetUnitPrice},checker_user_id=#{a.checkerUserId},check_time=#{a.checkTime},"
            + "status='finance_pending',decision_reason=NULL,updater=#{a.updater},update_time=NOW() WHERE tenant_id=#{tenant} AND id=#{a.id} AND status='warehouse_pending' AND deleted=0")
    int saveWarehouseCheck(@Param("tenant") Long tenant,@Param("a") ProjectStockCostAdjustmentDO adjustment);
    @Select("<script>SELECT after_snapshot FROM project_operation_log WHERE tenant_id=#{tenant} AND object_code='project_stock_cost_adjustment' AND biz_id=#{id} AND action_type=#{action} AND deleted=0 <if test='task != null'>AND JSON_UNQUOTE(JSON_EXTRACT(after_snapshot,'$.taskId'))=#{task}</if> ORDER BY id</script>")
    List<String> snapshots(@Param("tenant") Long tenant,@Param("id") Long id,@Param("action") String action,@Param("task") String task);
}
