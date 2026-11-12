package cn.iocoder.yudao.module.project.dal.mysql.stockcost;

import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import org.apache.ibatis.annotations.*;
import java.util.List;

/** 仅供已授权成本调整详情的一致快照查询，不持写锁、不按月份或项目状态缩小范围。 */
@Mapper
public interface ProjectStockCostImpactPreviewMapper {
    @Select("SELECT * FROM project_stock_batch_consumption WHERE tenant_id=#{tenant} AND batch_id=#{batchId} ORDER BY id")
    List<ProjectStockBatchConsumptionDO> affected(@Param("tenant") Long tenant,@Param("batchId") Long batchId);
    @Select("SELECT * FROM project_material_requisition WHERE tenant_id=#{tenant} AND id=#{id}")
    ProjectMaterialRequisitionDO requisition(@Param("tenant") Long tenant,@Param("id") Long id);
    @Select({"<script>SELECT COUNT(*) FROM project_stock_ledger WHERE tenant_id=#{tenant} AND reverse_source_id IN",
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach></script>"})
    int reversals(@Param("tenant") Long tenant,@Param("ids") List<Long> ids);
}
