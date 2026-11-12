package cn.iocoder.yudao.module.project.dal.mysql.stockcost;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.ProjectStockCostAdjustmentDO;
import org.apache.ibatis.annotations.Mapper;
import java.util.List;

@Mapper
public interface ProjectStockCostAdjustmentMapper extends BaseMapperX<ProjectStockCostAdjustmentDO> {
    default ProjectStockCostAdjustmentDO selectByRequestKey(Long tenantId, String requestKey) {
        return selectOne(new LambdaQueryWrapperX<ProjectStockCostAdjustmentDO>()
                .eq(ProjectStockCostAdjustmentDO::getTenantId, tenantId).eq(ProjectStockCostAdjustmentDO::getRequestKey, requestKey));
    }

    default List<ProjectStockCostAdjustmentDO> selectByBatchId(Long tenantId, Long batchId) {
        return selectList(new LambdaQueryWrapperX<ProjectStockCostAdjustmentDO>()
                .eq(ProjectStockCostAdjustmentDO::getTenantId, tenantId).eq(ProjectStockCostAdjustmentDO::getBatchId, batchId)
                .orderByAsc(ProjectStockCostAdjustmentDO::getId));
    }
}
