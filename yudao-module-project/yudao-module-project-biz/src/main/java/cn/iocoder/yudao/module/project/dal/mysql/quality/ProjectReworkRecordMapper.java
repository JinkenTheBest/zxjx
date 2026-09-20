package cn.iocoder.yudao.module.project.dal.mysql.quality;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.enums.ProjectReworkStatusEnum;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Arrays;

/**
 * Project rework record mapper.
 */
@Mapper
public interface ProjectReworkRecordMapper extends BaseMapperX<ProjectReworkRecordDO> {

    default PageResult<ProjectReworkRecordDO> selectPage(ProjectReworkPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectReworkRecordDO>()
                .likeIfPresent(ProjectReworkRecordDO::getReworkNo, reqVO.getReworkNo())
                .eqIfPresent(ProjectReworkRecordDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectReworkRecordDO::getAcceptanceId, reqVO.getAcceptanceId())
                .eqIfPresent(ProjectReworkRecordDO::getStatus, reqVO.getStatus())
                .eqIfPresent(ProjectReworkRecordDO::getRoundNo, reqVO.getRoundNo())
                .orderByDesc(ProjectReworkRecordDO::getCreateTime)
                .orderByDesc(ProjectReworkRecordDO::getId));
    }

    default ProjectReworkRecordDO selectByReworkNo(String reworkNo) {
        return selectOne(new LambdaQueryWrapperX<ProjectReworkRecordDO>()
                .eq(ProjectReworkRecordDO::getReworkNo, reworkNo));
    }

    default ProjectReworkRecordDO selectByAcceptanceId(Long acceptanceId) {
        return selectOne(new LambdaQueryWrapperX<ProjectReworkRecordDO>()
                .eq(ProjectReworkRecordDO::getAcceptanceId, acceptanceId)
                .orderByDesc(ProjectReworkRecordDO::getId));
    }

    default ProjectReworkRecordDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectReworkRecordDO::getId, id);
    }

    default List<ProjectReworkRecordDO> selectListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ProjectReworkRecordDO>()
                .eq(ProjectReworkRecordDO::getProjectId, projectId)
                .orderByAsc(ProjectReworkRecordDO::getRoundNo)
                .orderByAsc(ProjectReworkRecordDO::getId));
    }

    default List<ProjectReworkRecordDO> selectPendingReinspectionOptions(Long projectId) {
        return DataPermissionUtils.executeIgnore(() -> selectList(
                new LambdaQueryWrapperX<ProjectReworkRecordDO>()
                        .eq(ProjectReworkRecordDO::getProjectId, projectId)
                        .eq(ProjectReworkRecordDO::getStatus,
                                ProjectReworkStatusEnum.PENDING_RECHECK.getStatus())
                        .orderByDesc(ProjectReworkRecordDO::getId)));
    }

    default boolean existsActiveRectificationByProjectId(Long projectId) {
        Long count = DataPermissionUtils.executeIgnore(() -> selectCount(
                new LambdaQueryWrapperX<ProjectReworkRecordDO>()
                        .eq(ProjectReworkRecordDO::getProjectId, projectId)
                        .in(ProjectReworkRecordDO::getStatus, Arrays.asList(
                                ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus(),
                                ProjectReworkStatusEnum.RECTIFYING.getStatus()))));
        return count != null && count > 0;
    }

    default List<ProjectReworkRecordDO> selectListByProjectIdForQualityTrace(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ProjectReworkRecordDO>()
                .eq(ProjectReworkRecordDO::getProjectId, projectId)
                .orderByAsc(ProjectReworkRecordDO::getRoundNo)
                .orderByAsc(ProjectReworkRecordDO::getId)
                .last("LIMIT 10001"));
    }

}
