package cn.iocoder.yudao.module.project.dal.mysql.stockcost;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.ProjectStockCostVoucherDO;
import org.apache.ibatis.annotations.Mapper;
import java.util.List;

@Mapper
public interface ProjectStockCostVoucherMapper extends BaseMapperX<ProjectStockCostVoucherDO> {
    default List<ProjectStockCostVoucherDO> selectByAdjustmentId(Long tenantId, Long adjustmentId) {
        return selectList(new LambdaQueryWrapperX<ProjectStockCostVoucherDO>()
                .eq(ProjectStockCostVoucherDO::getTenantId, tenantId).eq(ProjectStockCostVoucherDO::getAdjustmentId, adjustmentId)
                .orderByAsc(ProjectStockCostVoucherDO::getId));
    }
}
