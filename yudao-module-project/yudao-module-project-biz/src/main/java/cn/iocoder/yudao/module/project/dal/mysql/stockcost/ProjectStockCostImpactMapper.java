package cn.iocoder.yudao.module.project.dal.mysql.stockcost;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.ProjectStockCostImpactDO;
import org.apache.ibatis.annotations.Mapper;
import java.util.List;

@Mapper
public interface ProjectStockCostImpactMapper extends BaseMapperX<ProjectStockCostImpactDO> {
    default List<ProjectStockCostImpactDO> selectByAdjustmentId(Long tenantId, Long adjustmentId) {
        return selectList(new LambdaQueryWrapperX<ProjectStockCostImpactDO>()
                .eq(ProjectStockCostImpactDO::getTenantId, tenantId).eq(ProjectStockCostImpactDO::getAdjustmentId, adjustmentId)
                .orderByAsc(ProjectStockCostImpactDO::getId));
    }
}
