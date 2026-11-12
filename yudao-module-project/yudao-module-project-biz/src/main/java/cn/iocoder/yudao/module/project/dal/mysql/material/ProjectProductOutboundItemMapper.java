package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundItemDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * Project product outbound item mapper.
 */
@Mapper
public interface ProjectProductOutboundItemMapper extends BaseMapperX<ProjectProductOutboundItemDO> {

    default List<ProjectProductOutboundItemDO> selectListByOutboundId(Long outboundId) {
        return selectList(new LambdaQueryWrapperX<ProjectProductOutboundItemDO>()
                .eq(ProjectProductOutboundItemDO::getOutboundId, outboundId)
                .orderByDesc(ProjectProductOutboundItemDO::getId));
    }

    default List<ProjectProductOutboundItemDO> selectListByOutboundIds(Collection<Long> outboundIds) {
        if (outboundIds == null || outboundIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ProjectProductOutboundItemDO>()
                .in(ProjectProductOutboundItemDO::getOutboundId, outboundIds)
                .orderByAsc(ProjectProductOutboundItemDO::getOutboundId)
                .orderByAsc(ProjectProductOutboundItemDO::getId)
                .last("LIMIT 10001"));
    }

    default int deleteByOutboundId(Long outboundId) {
        return delete(ProjectProductOutboundItemDO::getOutboundId, outboundId);
    }

    default List<ProjectProductOutboundItemDO> selectWarehouseSnapshotsByOutboundIds(Collection<Long> outboundIds) {
        if (outboundIds == null || outboundIds.isEmpty()) return Collections.emptyList();
        return selectList(new LambdaQueryWrapperX<ProjectProductOutboundItemDO>()
                .select(ProjectProductOutboundItemDO::getOutboundId, ProjectProductOutboundItemDO::getWarehouseCode,
                        ProjectProductOutboundItemDO::getWarehouseName)
                .in(ProjectProductOutboundItemDO::getOutboundId, outboundIds)
                .orderByAsc(ProjectProductOutboundItemDO::getId));
    }

}
