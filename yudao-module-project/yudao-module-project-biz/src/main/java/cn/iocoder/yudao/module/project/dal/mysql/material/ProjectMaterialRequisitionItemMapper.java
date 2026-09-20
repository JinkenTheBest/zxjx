package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * Project material requisition item mapper.
 */
@Mapper
public interface ProjectMaterialRequisitionItemMapper extends BaseMapperX<ProjectMaterialRequisitionItemDO> {

    default List<ProjectMaterialRequisitionItemDO> selectListByRequisitionId(Long requisitionId) {
        return selectList(new LambdaQueryWrapperX<ProjectMaterialRequisitionItemDO>()
                .eq(ProjectMaterialRequisitionItemDO::getRequisitionId, requisitionId)
                .orderByDesc(ProjectMaterialRequisitionItemDO::getId));
    }

    default List<ProjectMaterialRequisitionItemDO> selectListByRequisitionIds(Collection<Long> requisitionIds) {
        if (requisitionIds == null || requisitionIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ProjectMaterialRequisitionItemDO>()
                .in(ProjectMaterialRequisitionItemDO::getRequisitionId, requisitionIds)
                .orderByAsc(ProjectMaterialRequisitionItemDO::getMaterialId)
                .orderByAsc(ProjectMaterialRequisitionItemDO::getId));
    }

    default int deleteByRequisitionId(Long requisitionId) {
        return delete(ProjectMaterialRequisitionItemDO::getRequisitionId, requisitionId);
    }

}
