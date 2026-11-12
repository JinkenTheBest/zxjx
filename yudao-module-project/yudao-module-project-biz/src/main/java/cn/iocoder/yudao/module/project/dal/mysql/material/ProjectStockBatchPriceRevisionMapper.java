package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchPriceRevisionDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface ProjectStockBatchPriceRevisionMapper extends BaseMapperX<ProjectStockBatchPriceRevisionDO> {
    default List<ProjectStockBatchPriceRevisionDO> selectByCostAdjustmentId(Long tenantId, Long costAdjustmentId) {
        return selectList(new LambdaQueryWrapperX<ProjectStockBatchPriceRevisionDO>()
                .eq(ProjectStockBatchPriceRevisionDO::getTenantId, tenantId)
                .eq(ProjectStockBatchPriceRevisionDO::getCostAdjustmentId, costAdjustmentId)
                .orderByAsc(ProjectStockBatchPriceRevisionDO::getBatchId).orderByAsc(ProjectStockBatchPriceRevisionDO::getId));
    }

    default List<ProjectStockBatchPriceRevisionDO> selectByBatchId(Long tenantId, Long batchId) {
        return selectList(new LambdaQueryWrapperX<ProjectStockBatchPriceRevisionDO>()
                .eq(ProjectStockBatchPriceRevisionDO::getTenantId, tenantId).eq(ProjectStockBatchPriceRevisionDO::getBatchId, batchId)
                .orderByAsc(ProjectStockBatchPriceRevisionDO::getVersion).orderByAsc(ProjectStockBatchPriceRevisionDO::getId));
    }
}
