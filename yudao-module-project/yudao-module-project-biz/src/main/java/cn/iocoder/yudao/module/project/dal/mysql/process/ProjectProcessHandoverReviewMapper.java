package cn.iocoder.yudao.module.project.dal.mysql.process;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessHandoverPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessHandoverReviewDO;
import cn.iocoder.yudao.module.project.enums.ProjectProcessHandoverStatusEnum;
import com.baomidou.mybatisplus.core.plugins.IgnoreStrategy;
import com.baomidou.mybatisplus.core.plugins.InterceptorIgnoreHelper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * Project process handover review mapper.
 */
@Mapper
public interface ProjectProcessHandoverReviewMapper extends BaseMapperX<ProjectProcessHandoverReviewDO> {

    default ProjectProcessHandoverReviewDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectProcessHandoverReviewDO::getId, id);
    }

    default ProjectProcessHandoverReviewDO selectLatestByTaskPair(Long previousTaskId, Long nextTaskId) {
        return selectOne(new LambdaQueryWrapperX<ProjectProcessHandoverReviewDO>()
                .eq(ProjectProcessHandoverReviewDO::getPreviousTaskId, previousTaskId)
                .eq(ProjectProcessHandoverReviewDO::getNextTaskId, nextTaskId)
                .orderByDesc(ProjectProcessHandoverReviewDO::getReviewRound)
                .orderByDesc(ProjectProcessHandoverReviewDO::getId)
                .last("LIMIT 1"));
    }

    default ProjectProcessHandoverReviewDO selectLatestByTaskPairForProcessFlow(
            Long previousTaskId, Long nextTaskId) {
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().dataPermission(true).build(),
                () -> selectLatestByTaskPair(previousTaskId, nextTaskId));
    }

    default ProjectProcessHandoverReviewDO selectPendingByRelatedTaskId(Long taskId) {
        return selectOne(new LambdaQueryWrapperX<ProjectProcessHandoverReviewDO>()
                .eq(ProjectProcessHandoverReviewDO::getStatus,
                        ProjectProcessHandoverStatusEnum.PENDING.getStatus())
                .and(query -> query.eq(ProjectProcessHandoverReviewDO::getPreviousTaskId, taskId)
                        .or()
                        .eq(ProjectProcessHandoverReviewDO::getNextTaskId, taskId))
                .orderByDesc(ProjectProcessHandoverReviewDO::getReviewRound)
                .orderByDesc(ProjectProcessHandoverReviewDO::getId)
                .last("LIMIT 1"));
    }

    default ProjectProcessHandoverReviewDO selectPendingByRelatedTaskIdForProcessFlow(Long taskId) {
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().dataPermission(true).build(),
                () -> selectPendingByRelatedTaskId(taskId));
    }

    default PageResult<ProjectProcessHandoverReviewDO> selectManagementPage(ProjectProcessHandoverPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectProcessHandoverReviewDO>()
                .eqIfPresent(ProjectProcessHandoverReviewDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectProcessHandoverReviewDO::getStatus, reqVO.getStatus())
                .orderByDesc(ProjectProcessHandoverReviewDO::getSubmittedAt)
                .orderByDesc(ProjectProcessHandoverReviewDO::getId));
    }

    default PageResult<ProjectProcessHandoverReviewDO> selectScopedPage(Long loginUserId,
            ProjectProcessHandoverPageReqVO pageReqVO) {
        return selectPage(pageReqVO, new LambdaQueryWrapperX<ProjectProcessHandoverReviewDO>()
                .eqIfPresent(ProjectProcessHandoverReviewDO::getProjectId, pageReqVO.getProjectId())
                .eqIfPresent(ProjectProcessHandoverReviewDO::getStatus, pageReqVO.getStatus())
                .eq(ProjectProcessHandoverReviewDO::getReviewerUserId, loginUserId)
                .orderByDesc(ProjectProcessHandoverReviewDO::getSubmittedAt)
                .orderByDesc(ProjectProcessHandoverReviewDO::getId));
    }

    default List<ProjectProcessHandoverReviewDO> selectListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ProjectProcessHandoverReviewDO>()
                .eq(ProjectProcessHandoverReviewDO::getProjectId, projectId)
                .orderByAsc(ProjectProcessHandoverReviewDO::getSubmittedAt)
                .orderByAsc(ProjectProcessHandoverReviewDO::getId)
                .last("LIMIT 10001"));
    }

}
