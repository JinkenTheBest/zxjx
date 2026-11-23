package cn.iocoder.yudao.module.project.dal.mysql.stockcost;

import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.*;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.*;
import java.util.List;
import java.util.Map;
import java.math.BigDecimal;

/** 已授权调整域内部事实；显式租户且保留租户插件，不改变普通页面数据范围。 */
@Mapper @InterceptorIgnore(dataPermission="true")
public interface ProjectStockCostAdjustmentPostingMapper {
    @Select("SELECT * FROM project_stock_cost_adjustment WHERE tenant_id=#{t} AND id=#{id} FOR UPDATE")
    ProjectStockCostAdjustmentDO lockAdjustment(@Param("t") Long tenant,@Param("id") Long id);
    @Select("SELECT * FROM project_stock_batch_consumption WHERE tenant_id=#{t} AND batch_id=#{id}")
    List<ProjectStockBatchConsumptionDO> discover(@Param("t") Long tenant,@Param("id") Long id);
    @Select("SELECT * FROM project_stock_batch_consumption WHERE tenant_id=#{t} AND batch_id=#{id} FOR UPDATE")
    List<ProjectStockBatchConsumptionDO> currentAffected(@Param("t") Long tenant,@Param("id") Long id);
    @Select("SELECT * FROM project_material_requisition WHERE tenant_id=#{t} AND id=#{id} FOR UPDATE")
    ProjectMaterialRequisitionDO lockRequisition(@Param("t") Long tenant,@Param("id") Long id);
    @Select("SELECT id FROM project_base WHERE tenant_id=#{t} AND id=#{id} AND deleted=0 FOR UPDATE")
    Long lockProject(@Param("t") Long tenant,@Param("id") Long id);
    @Select("SELECT id FROM project_warehouse WHERE tenant_id=#{t} AND id=#{id} AND deleted=0 FOR SHARE")
    Long lockWarehouse(@Param("t") Long tenant,@Param("id") Long id);
    @Select("SELECT id FROM project_material WHERE tenant_id=#{t} AND id=#{id} AND deleted=0 FOR UPDATE")
    Long lockMaterial(@Param("t") Long tenant,@Param("id") Long id);
    @Select("SELECT * FROM project_stock_batch WHERE tenant_id=#{t} AND id=#{id}")
    ProjectStockBatchDO readBatch(@Param("t") Long tenant,@Param("id") Long id);
    @Select("SELECT * FROM project_purchase_inbound_item WHERE tenant_id=#{t} AND id=#{id}")
    ProjectPurchaseInboundItemDO readSourceItem(@Param("t") Long tenant,@Param("id") Long id);
    @Select("SELECT * FROM project_purchase_inbound WHERE tenant_id=#{t} AND id=#{id}")
    ProjectPurchaseInboundDO readSource(@Param("t") Long tenant,@Param("id") Long id);
    @Select("SELECT * FROM project_stock_cost_voucher WHERE tenant_id=#{t} AND adjustment_id=#{id} FOR UPDATE")
    List<ProjectStockCostVoucherDO> vouchers(@Param("t") Long tenant,@Param("id") Long id);
    @Select("SELECT * FROM project_stock_cost_impact WHERE tenant_id=#{t} AND adjustment_id=#{id} FOR UPDATE")
    List<ProjectStockCostImpactDO> impacts(@Param("t") Long tenant,@Param("id") Long id);
    @Select("SELECT * FROM project_operation_log WHERE tenant_id=#{t} AND object_code='project_stock_cost_adjustment' AND biz_id=#{id} AND action_type='stock_cost_post' FOR UPDATE")
    @Results({@Result(column="before_snapshot",property="beforeSnapshot",javaType=Map.class,typeHandler=ProjectOperationLogDO.SnapshotTypeHandler.class),
            @Result(column="after_snapshot",property="afterSnapshot",javaType=Map.class,typeHandler=ProjectOperationLogDO.SnapshotTypeHandler.class)})
    List<ProjectOperationLogDO> postingLogs(@Param("t") Long tenant,@Param("id") Long id);
    @Select("SELECT * FROM project_stock_batch_price_revision WHERE tenant_id=#{t} AND cost_adjustment_id=#{id} FOR UPDATE")
    List<ProjectStockBatchPriceRevisionDO> revisions(@Param("t") Long tenant,@Param("id") Long id);
    @Select("SELECT (SELECT COUNT(*) FROM project_stock_cost_voucher WHERE tenant_id=#{t} AND adjustment_id=#{id}) + (SELECT COUNT(*) FROM project_stock_cost_impact WHERE tenant_id=#{t} AND adjustment_id=#{id}) + (SELECT COUNT(*) FROM project_stock_batch_price_revision WHERE tenant_id=#{t} AND cost_adjustment_id=#{id})")
    int visibleFacts(@Param("t") Long tenant,@Param("id") Long id);
    @Update("UPDATE project_stock_batch SET effective_unit_price=#{r.afterUnitPrice},effective_gross_unit_price=#{r.afterGrossUnitPrice},"
            + "effective_tax_rate=#{r.afterTaxRate},effective_net_unit_price=#{r.afterNetUnitPrice},effective_adjustment_id=#{r.costAdjustmentId},"
            + "price_version=#{r.version},updater=#{operator},update_time=CURRENT_TIMESTAMP WHERE tenant_id=#{t} AND id=#{r.batchId} "
            + "AND deleted=0 AND price_version=#{version} AND effective_unit_price=#{r.beforeUnitPrice}")
    int changePrice(@Param("t") Long tenant,@Param("version") Integer version,
                    @Param("r") ProjectStockBatchPriceRevisionDO revision,@Param("operator") String operator);
}
