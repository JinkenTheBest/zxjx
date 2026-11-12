package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchConsumptionDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface ProjectStockBatchConsumptionMapper extends BaseMapperX<ProjectStockBatchConsumptionDO> {
    default List<ProjectStockBatchConsumptionDO> selectByBusinessLine(Long tenantId, String bizType, Long bizId, Long bizItemId) {
        return selectList(new LambdaQueryWrapperX<ProjectStockBatchConsumptionDO>()
                .eq(ProjectStockBatchConsumptionDO::getTenantId, tenantId)
                .eq(ProjectStockBatchConsumptionDO::getBizType, bizType)
                .eq(ProjectStockBatchConsumptionDO::getBizId, bizId).eq(ProjectStockBatchConsumptionDO::getBizItemId, bizItemId)
                .orderByAsc(ProjectStockBatchConsumptionDO::getId));
    }

    default List<ProjectStockBatchConsumptionDO> selectByBatchId(Long tenantId, Long batchId) {
        return selectList(new LambdaQueryWrapperX<ProjectStockBatchConsumptionDO>()
                .eq(ProjectStockBatchConsumptionDO::getTenantId, tenantId).eq(ProjectStockBatchConsumptionDO::getBatchId, batchId)
                .orderByAsc(ProjectStockBatchConsumptionDO::getId));
    }
}
