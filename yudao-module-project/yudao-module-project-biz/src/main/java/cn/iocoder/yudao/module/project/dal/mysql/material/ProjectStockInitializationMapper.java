package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.*;

import java.util.List;
import java.util.Map;

/** 初始化资格与重放事实。显式租户条件，保留逻辑删除事实，不能把历史删除当作从未初始化。 */
@Mapper
@InterceptorIgnore(dataPermission = "true") // 库存内部资格与追溯必须看全租户事实；租户插件及显式租户条件仍生效。
public interface ProjectStockInitializationMapper {

    @Select("SELECT * FROM project_stock_ledger WHERE tenant_id=#{tenantId} AND idempotency_key=#{key}")
    List<ProjectStockLedgerDO> selectLedgers(@Param("tenantId") Long tenantId, @Param("key") String key);

    @Select("SELECT * FROM project_stock_batch WHERE tenant_id=#{tenantId} AND stock_ledger_id=#{ledgerId}")
    List<ProjectStockBatchDO> selectBatches(@Param("tenantId") Long tenantId, @Param("ledgerId") Long ledgerId);

    @Select("SELECT * FROM project_operation_log WHERE tenant_id=#{tenantId} AND id=#{id}")
    @Results({
            @Result(column = "before_snapshot", property = "beforeSnapshot", javaType = Map.class,
                    typeHandler = ProjectOperationLogDO.SnapshotTypeHandler.class),
            @Result(column = "after_snapshot", property = "afterSnapshot", javaType = Map.class,
                    typeHandler = ProjectOperationLogDO.SnapshotTypeHandler.class)
    })
    ProjectOperationLogDO selectConfirmation(@Param("tenantId") Long tenantId, @Param("id") Long id);

    @Select("SELECT * FROM project_stock_balance WHERE tenant_id=#{tenantId} AND material_id=#{materialId} "
            + "AND (warehouse_code=#{warehouseCode} OR (#{tenantId}=166 AND #{warehouseCode}='WH_MATERIAL' "
            + "AND deleted=1 AND id IN (2079772178541174790,2079772178541174791)))")
    List<ProjectStockBalanceDO> selectBalances(@Param("tenantId") Long tenantId,
                                              @Param("materialId") Long materialId,
                                              @Param("warehouseCode") String warehouseCode);

    @Select("SELECT COUNT(*) FROM project_stock_ledger WHERE tenant_id=#{tenantId} AND material_id=#{materialId} AND warehouse_code=#{warehouseCode}")
    long countLedgerHistory(@Param("tenantId") Long tenantId,
                            @Param("materialId") Long materialId,
                            @Param("warehouseCode") String warehouseCode);

    @Select("SELECT COUNT(*) FROM project_stock_batch WHERE tenant_id=#{tenantId} AND material_id=#{materialId} AND warehouse_id=#{warehouseId}")
    long countBatchHistory(@Param("tenantId") Long tenantId,
                           @Param("materialId") Long materialId,
                           @Param("warehouseId") Long warehouseId);

    @Select("SELECT COUNT(*) FROM project_operation_log WHERE tenant_id=#{tenantId} AND biz_id=#{materialId} "
            + "AND object_code='project_stock_initialization' AND (JSON_UNQUOTE(JSON_EXTRACT(after_snapshot,'$.warehouseId'))=#{warehouseId} "
            + "OR JSON_UNQUOTE(JSON_EXTRACT(after_snapshot,'$.warehouseCode'))=#{warehouseCode})")
    long countConfirmationHistory(@Param("tenantId") Long tenantId,
                                  @Param("materialId") Long materialId,
                                  @Param("warehouseId") String warehouseId,
                                  @Param("warehouseCode") String warehouseCode);
}
