package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.*;
import java.math.BigDecimal;
import java.util.List;

/** FIFO内部锁定事实。显式租户条件与租户插件同时保留；重放不遗漏已逻辑删除的事实。 */
@Mapper
@InterceptorIgnore(dataPermission = "true")
public interface ProjectStockFifoMapper {
    @Select({"<script>SELECT * FROM project_stock_ledger WHERE tenant_id=#{tenantId} AND reverse_source_id IN",
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach> FOR UPDATE</script>"})
    List<ProjectStockLedgerDO> lockReversals(@Param("tenantId") Long tenantId, @Param("ids") List<Long> ids);

    @Update("UPDATE project_stock_batch SET remaining_qty=remaining_qty+#{qty},updater=#{operator},update_time=CURRENT_TIMESTAMP "
            + "WHERE tenant_id=#{tenantId} AND id=#{id} AND deleted=0 AND remaining_qty>=0 "
            + "AND #{qty}>0 AND remaining_qty+#{qty}<=inbound_qty")
    int restoreBatch(@Param("tenantId") Long tenantId, @Param("id") Long id,
            @Param("qty") BigDecimal qty, @Param("operator") String operator);

    @Select("SELECT * FROM project_stock_ledger WHERE tenant_id=#{tenantId} AND biz_type=#{bizType} AND biz_id=#{bizId} FOR UPDATE")
    List<ProjectStockLedgerDO> lockDocumentLedgers(@Param("tenantId") Long tenantId,
            @Param("bizType") String bizType, @Param("bizId") Long bizId);

    @Select("SELECT * FROM project_stock_batch_consumption WHERE tenant_id=#{tenantId} AND biz_type=#{bizType} AND biz_id=#{bizId} FOR UPDATE")
    List<ProjectStockBatchConsumptionDO> lockDocumentConsumptions(@Param("tenantId") Long tenantId,
            @Param("bizType") String bizType, @Param("bizId") Long bizId);

    /** 仅首次批准的冲突/自写集合检查；不能用于重放或跨事务幂等。 */
    @Select("SELECT * FROM project_stock_ledger WHERE tenant_id=#{tenantId} AND biz_type=#{bizType} AND biz_id=#{bizId}")
    List<ProjectStockLedgerDO> readDocumentLedgers(@Param("tenantId") Long tenantId, @Param("bizType") String bizType, @Param("bizId") Long bizId);

    @Select("SELECT * FROM project_stock_batch_consumption WHERE tenant_id=#{tenantId} AND biz_type=#{bizType} AND biz_id=#{bizId}")
    List<ProjectStockBatchConsumptionDO> readDocumentConsumptions(@Param("tenantId") Long tenantId, @Param("bizType") String bizType, @Param("bizId") Long bizId);

    @Select("SELECT * FROM project_stock_ledger WHERE tenant_id=#{tenantId} AND idempotency_key=#{key}")
    List<ProjectStockLedgerDO> readWrittenLedger(@Param("tenantId") Long tenantId, @Param("key") String key);

    @Select("SELECT * FROM project_stock_ledger WHERE tenant_id=#{tenantId} AND id=#{id} FOR UPDATE")
    ProjectStockLedgerDO lockLedger(@Param("tenantId") Long tenantId, @Param("id") Long id);

    @Select("SELECT * FROM project_stock_batch_consumption WHERE tenant_id=#{tenantId} AND id=#{id} FOR UPDATE")
    ProjectStockBatchConsumptionDO lockConsumption(@Param("tenantId") Long tenantId, @Param("id") Long id);

    // 调用方已按ID锁全部物料；不拼ORDER BY，避免租户插件把排序移到FOR UPDATE之后。
    @Select("SELECT * FROM project_stock_balance WHERE tenant_id=#{tenantId} AND material_id=#{materialId} AND deleted=0 FOR UPDATE")
    List<ProjectStockBalanceDO> lockBalances(@Param("tenantId") Long tenantId, @Param("materialId") Long materialId);

    @Select("SELECT * FROM project_stock_batch WHERE tenant_id=#{tenantId} AND warehouse_id=#{warehouseId} "
            + "AND material_id=#{materialId} AND deleted=0 FOR UPDATE")
    List<ProjectStockBatchDO> lockBatches(@Param("tenantId") Long tenantId,
            @Param("warehouseId") Long warehouseId, @Param("materialId") Long materialId);

    @Select({"<script>SELECT id, material_id, warehouse_code, inbound_time, remaining_qty, effective_unit_price, price_version",
            "FROM project_stock_batch WHERE tenant_id=#{tenantId} AND warehouse_id=#{warehouseId} AND deleted=0",
            "AND material_id IN <foreach collection='materialIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>",
            "ORDER BY material_id, inbound_time, id</script>"})
    List<ProjectStockBatchDO> readRequisitionBatches(@Param("tenantId") Long tenantId,
            @Param("warehouseId") Long warehouseId, @Param("materialIds") List<Long> materialIds);

    @Select("SELECT * FROM project_stock_batch WHERE tenant_id=#{tenantId} AND id=#{id} FOR UPDATE")
    ProjectStockBatchDO lockBatch(@Param("tenantId") Long tenantId, @Param("id") Long id);

    @Select("SELECT * FROM project_stock_ledger WHERE tenant_id=#{tenantId} AND biz_type=#{bizType} "
            + "AND biz_id=#{bizId} AND biz_item_id=#{bizItemId} FOR UPDATE")
    List<ProjectStockLedgerDO> lockLedgers(@Param("tenantId") Long tenantId, @Param("bizType") String bizType,
            @Param("bizId") Long bizId, @Param("bizItemId") Long bizItemId);

    @Select("SELECT * FROM project_stock_batch_consumption WHERE tenant_id=#{tenantId} AND biz_type=#{bizType} "
            + "AND biz_id=#{bizId} AND biz_item_id=#{bizItemId} FOR UPDATE")
    List<ProjectStockBatchConsumptionDO> lockConsumptions(@Param("tenantId") Long tenantId,
            @Param("bizType") String bizType, @Param("bizId") Long bizId, @Param("bizItemId") Long bizItemId);

    @Update("UPDATE project_stock_batch SET remaining_qty=remaining_qty-#{qty},updater=#{operator},update_time=CURRENT_TIMESTAMP "
            + "WHERE tenant_id=#{tenantId} AND id=#{id} AND remaining_qty>=#{qty} AND deleted=0")
    int decreaseBatch(@Param("tenantId") Long tenantId, @Param("id") Long id,
            @Param("qty") BigDecimal qty, @Param("operator") String operator);
}
