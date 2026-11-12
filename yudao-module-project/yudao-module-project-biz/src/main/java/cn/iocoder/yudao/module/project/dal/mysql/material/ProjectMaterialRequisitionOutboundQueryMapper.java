package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionOutboundPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.companycost.ProjectCompanyCostDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.*;
import java.util.List;

/** 主单保留原Dept/tenant过滤；事实方法仅接受已授权来源集合，显式tenant且包含删除记录用于拒绝。 */
@Mapper
public interface ProjectMaterialRequisitionOutboundQueryMapper extends BaseMapperX<ProjectMaterialRequisitionDO> {
    String IDS = "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>";

    default List<ProjectMaterialRequisitionDO> selectAuthorizedHeaders(List<Long> ids) {
        return selectList(new LambdaQueryWrapperX<ProjectMaterialRequisitionDO>().in(ProjectMaterialRequisitionDO::getId, ids));
    }

    default PageResult<ProjectMaterialRequisitionDO> selectOutboundPage(ProjectMaterialRequisitionOutboundPageReqVO request) {
        return selectPage(request, new LambdaQueryWrapperX<ProjectMaterialRequisitionDO>()
                .eq(ProjectMaterialRequisitionDO::getApprovalStatus, "confirmed")
                .likeIfPresent(ProjectMaterialRequisitionDO::getRequisitionNo, request.getRequisitionNo())
                .exists("SELECT 1 FROM project_stock_batch_consumption c JOIN project_material_requisition_item i"
                        + " ON i.id=c.biz_item_id AND i.tenant_id=c.tenant_id"
                        + " WHERE c.tenant_id=project_material_requisition.tenant_id"
                        + " AND c.biz_type='material_requisition' AND c.biz_id=project_material_requisition.id"
                        + " AND i.requisition_id=project_material_requisition.id AND i.warehouse_id=" + request.getWarehouseId())
                .orderByDesc(ProjectMaterialRequisitionDO::getId));
    }

    /** 仅接收上游按领料原权限读取的头单ID；事实读取不得再附加项目权限。 */
    @InterceptorIgnore(dataPermission = "true")
    @Select("<script>SELECT biz_id FROM project_stock_ledger WHERE tenant_id=#{tenant}"
            + " AND biz_type='material_requisition' AND direction='out' AND reverse_flag=0"
            + " AND biz_id IN " + IDS
            + " GROUP BY biz_id HAVING MAX(create_time) &gt;= #{start} AND MAX(create_time) &lt; #{endExclusive}</script>")
    List<Long> selectAuthorizedIdsInOutboundPeriod(@Param("tenant") Long tenant, @Param("ids") List<Long> ids,
            @Param("start") java.time.LocalDateTime start, @Param("endExclusive") java.time.LocalDateTime endExclusive);

    @InterceptorIgnore(dataPermission = "true")
    @Select("<script>SELECT * FROM project_material_requisition_item WHERE tenant_id=#{tenant} AND requisition_id IN " + IDS + "</script>")
    List<ProjectMaterialRequisitionItemDO> readItems(@Param("tenant") Long tenant, @Param("ids") List<Long> ids);

    @InterceptorIgnore(dataPermission = "true")
    @Select("<script>SELECT * FROM project_stock_ledger WHERE tenant_id=#{tenant} AND ((biz_type='material_requisition' AND biz_id IN " + IDS + ")"
            + " OR <foreach collection='ids' item='id' open='(' separator=' OR ' close=')'>idempotency_key LIKE CONCAT('fifo:material_requisition:',#{id},':%')</foreach>)</script>")
    List<ProjectStockLedgerDO> readLedgers(@Param("tenant") Long tenant, @Param("ids") List<Long> ids);

    @InterceptorIgnore(dataPermission = "true")
    @Select("<script>SELECT * FROM project_stock_batch_consumption WHERE tenant_id=#{tenant} AND ((biz_type='material_requisition' AND biz_id IN " + IDS + ")"
            + "<if test='ledgerIds.size() > 0'> OR stock_ledger_id IN <foreach collection='ledgerIds' item='id' open='(' separator=',' close=')'>#{id}</foreach></if>)</script>")
    List<ProjectStockBatchConsumptionDO> readConsumptions(@Param("tenant") Long tenant, @Param("ids") List<Long> ids, @Param("ledgerIds") List<Long> ledgerIds);

    @InterceptorIgnore(dataPermission = "true")
    @Select("<script>SELECT * FROM project_stock_batch WHERE tenant_id=#{tenant} AND id IN " + IDS + "</script>")
    List<ProjectStockBatchDO> readBatches(@Param("tenant") Long tenant, @Param("ids") List<Long> ids);

    @InterceptorIgnore(dataPermission = "true")
    @Select("<script>SELECT * FROM project_stock_batch_price_revision WHERE tenant_id=#{tenant} AND batch_id IN " + IDS + " ORDER BY version,id</script>")
    List<ProjectStockBatchPriceRevisionDO> readPriceRevisions(@Param("tenant") Long tenant, @Param("ids") List<Long> ids);

    @InterceptorIgnore(dataPermission = "true")
    @Select("<script>SELECT * FROM project_warehouse WHERE tenant_id=#{tenant} AND id IN " + IDS + "</script>")
    List<ProjectWarehouseDO> readWarehouses(@Param("tenant") Long tenant, @Param("ids") List<Long> ids);

    @InterceptorIgnore(dataPermission = "true")
    @Select("<script>SELECT * FROM project_material WHERE tenant_id=#{tenant} AND id IN " + IDS + "</script>")
    List<ProjectMaterialDO> readMaterials(@Param("tenant") Long tenant, @Param("ids") List<Long> ids);

    @InterceptorIgnore(dataPermission = "true")
    @Select("<script>SELECT * FROM project_cost_ledger WHERE tenant_id=#{tenant} AND source_type='material_requisition' AND (source_id IN " + IDS + " OR source_document_id IN " + IDS + ")</script>")
    List<ProjectCostLedgerDO> readProjectCosts(@Param("tenant") Long tenant, @Param("ids") List<Long> ids);

    @InterceptorIgnore(dataPermission = "true")
    @Select("<script>SELECT * FROM project_company_cost WHERE tenant_id=#{tenant} AND source_type='MATERIAL_REQUISITION' AND (source_id IN " + IDS + " OR source_document_id IN " + IDS + ")</script>")
    List<ProjectCompanyCostDO> readCompanyCosts(@Param("tenant") Long tenant, @Param("ids") List<Long> ids);
}
