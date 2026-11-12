package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface ProjectStockBatchMapper extends BaseMapperX<ProjectStockBatchDO> {
    default ProjectStockBatchDO selectByTenantAndId(Long tenantId, Long id) {
        return selectOne(new LambdaQueryWrapperX<ProjectStockBatchDO>()
                .eq(ProjectStockBatchDO::getTenantId, tenantId).eq(ProjectStockBatchDO::getId, id));
    }

    default ProjectStockBatchDO selectBySource(Long tenantId, Long warehouseId, String sourceType, Long sourceId) {
        return selectOne(new LambdaQueryWrapperX<ProjectStockBatchDO>()
                .eq(ProjectStockBatchDO::getTenantId, tenantId).eq(ProjectStockBatchDO::getWarehouseId, warehouseId)
                .eq(ProjectStockBatchDO::getSourceType, sourceType).eq(ProjectStockBatchDO::getSourceId, sourceId));
    }

    default List<ProjectStockBatchDO> selectByPurchasePlanItem(Long tenantId, Long warehouseId, Long purchasePlanItemId) {
        return selectList(new LambdaQueryWrapperX<ProjectStockBatchDO>()
                .eq(ProjectStockBatchDO::getTenantId, tenantId).eq(ProjectStockBatchDO::getWarehouseId, warehouseId)
                .eq(ProjectStockBatchDO::getPurchasePlanItemId, purchasePlanItemId)
                .orderByAsc(ProjectStockBatchDO::getInboundTime).orderByAsc(ProjectStockBatchDO::getId));
    }
}
