package cn.iocoder.yudao.module.project.dal.mysql.technical;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.technical.vo.ProjectTechnicalPreparePageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.technical.ProjectTechnicalPrepareDO;
import cn.iocoder.yudao.module.project.enums.ProjectTechnicalPrepareStatusEnum;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * Project technical preparation mapper.
 */
@Mapper
public interface ProjectTechnicalPrepareMapper extends BaseMapperX<ProjectTechnicalPrepareDO> {

    default List<ProjectTechnicalPrepareDO> selectUploadedByProjectIds(List<Long> projectIds) {
        return selectList(new LambdaQueryWrapperX<ProjectTechnicalPrepareDO>()
                .select(ProjectTechnicalPrepareDO::getProjectId)
                .in(ProjectTechnicalPrepareDO::getProjectId, projectIds)
                .ne(ProjectTechnicalPrepareDO::getStatus, ProjectTechnicalPrepareStatusEnum.VOIDED.getStatus())
                .groupBy(ProjectTechnicalPrepareDO::getProjectId));
    }

    default PageResult<ProjectTechnicalPrepareDO> selectPage(ProjectTechnicalPreparePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectTechnicalPrepareDO>()
                .likeIfPresent(ProjectTechnicalPrepareDO::getPrepareNo, reqVO.getPrepareNo())
                .eqIfPresent(ProjectTechnicalPrepareDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectTechnicalPrepareDO::getStatus, reqVO.getStatus())
                .orderByDesc(ProjectTechnicalPrepareDO::getId));
    }

    default ProjectTechnicalPrepareDO selectByPrepareNo(String prepareNo) {
        return selectOne(ProjectTechnicalPrepareDO::getPrepareNo, prepareNo);
    }

    default ProjectTechnicalPrepareDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectTechnicalPrepareDO::getId, id);
    }

    default ProjectTechnicalPrepareDO selectConfirmedByProjectId(Long projectId) {
        return selectOne(new LambdaQueryWrapperX<ProjectTechnicalPrepareDO>()
                .eq(ProjectTechnicalPrepareDO::getProjectId, projectId)
                .eq(ProjectTechnicalPrepareDO::getStatus, ProjectTechnicalPrepareStatusEnum.CONFIRMED.getStatus())
                .orderByDesc(ProjectTechnicalPrepareDO::getId)
                .last("LIMIT 1"));
    }

    default List<ProjectTechnicalPrepareDO> selectConfirmedListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ProjectTechnicalPrepareDO>()
                .eq(ProjectTechnicalPrepareDO::getProjectId, projectId)
                .eq(ProjectTechnicalPrepareDO::getStatus, ProjectTechnicalPrepareStatusEnum.CONFIRMED.getStatus())
                .orderByAsc(ProjectTechnicalPrepareDO::getId));
    }

}
