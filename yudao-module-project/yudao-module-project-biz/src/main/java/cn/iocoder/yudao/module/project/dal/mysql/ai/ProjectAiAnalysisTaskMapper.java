package cn.iocoder.yudao.module.project.dal.mysql.ai;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import cn.iocoder.yudao.module.project.enums.ProjectAiTaskStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.List;

/**
 * Project AI analysis task mapper.
 */
@Mapper
public interface ProjectAiAnalysisTaskMapper extends BaseMapperX<ProjectAiAnalysisTaskDO> {

    default ProjectAiAnalysisTaskDO selectByTaskNo(String taskNo) {
        return selectOne(ProjectAiAnalysisTaskDO::getTaskNo, taskNo);
    }

    default List<ProjectAiAnalysisTaskDO> selectListByBiz(String bizType, Long bizId) {
        return selectList(new LambdaQueryWrapperX<ProjectAiAnalysisTaskDO>()
                .eq(ProjectAiAnalysisTaskDO::getBizType, bizType)
                .eq(ProjectAiAnalysisTaskDO::getBizId, bizId)
                .orderByDesc(ProjectAiAnalysisTaskDO::getId));
    }

    default PageResult<ProjectAiAnalysisTaskDO> selectPage(ProjectAiTaskPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectAiAnalysisTaskDO>()
                .eqIfPresent(ProjectAiAnalysisTaskDO::getBizType, reqVO.getBizType())
                .eqIfPresent(ProjectAiAnalysisTaskDO::getBizId, reqVO.getBizId())
                .eqIfPresent(ProjectAiAnalysisTaskDO::getTriggerType, reqVO.getTriggerType())
                .eqIfPresent(ProjectAiAnalysisTaskDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ProjectAiAnalysisTaskDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ProjectAiAnalysisTaskDO::getCreateTime)
                .orderByDesc(ProjectAiAnalysisTaskDO::getId));
    }

    default List<ProjectAiAnalysisTaskDO> selectPendingList(Integer limit) {
        int safeLimit = limit == null ? 20 : Math.max(1, Math.min(limit, 100));
        return selectList(new LambdaQueryWrapperX<ProjectAiAnalysisTaskDO>()
                .eq(ProjectAiAnalysisTaskDO::getStatus, ProjectAiTaskStatusEnum.PENDING.getStatus())
                .ne(ProjectAiAnalysisTaskDO::getBizType, ProjectBizTypeConstants.AI_ANALYSIS)
                .orderByAsc(ProjectAiAnalysisTaskDO::getId)
                .last("LIMIT " + safeLimit));
    }

    default List<ProjectAiAnalysisTaskDO> selectPendingSnapshotList(Integer limit) {
        int safeLimit = limit == null ? 20 : Math.max(1, Math.min(limit, 100));
        return selectList(new LambdaQueryWrapperX<ProjectAiAnalysisTaskDO>()
                .eq(ProjectAiAnalysisTaskDO::getBizType, ProjectBizTypeConstants.AI_ANALYSIS)
                .eq(ProjectAiAnalysisTaskDO::getStatus, ProjectAiTaskStatusEnum.PENDING.getStatus())
                .orderByAsc(ProjectAiAnalysisTaskDO::getId)
                .last("LIMIT " + safeLimit));
    }

    default ProjectAiAnalysisTaskDO selectBySnapshotKey(String scopeKey, LocalDate snapshotDate) {
        return selectOne(new LambdaQueryWrapperX<ProjectAiAnalysisTaskDO>()
                .eq(ProjectAiAnalysisTaskDO::getScopeKey, scopeKey)
                .eq(ProjectAiAnalysisTaskDO::getSnapshotDate, snapshotDate)
                .orderByDesc(ProjectAiAnalysisTaskDO::getSnapshotVersion)
                .orderByDesc(ProjectAiAnalysisTaskDO::getId));
    }

    default int updateSnapshotToRunning(Long id, String expectedStatus, String executionToken) {
        return update(ProjectAiAnalysisTaskDO.builder()
                        .status(ProjectAiTaskStatusEnum.RUNNING.getStatus())
                        .executionToken(executionToken)
                        .build(),
                new LambdaUpdateWrapper<ProjectAiAnalysisTaskDO>()
                        .set(ProjectAiAnalysisTaskDO::getErrorMessage, null)
                        .eq(ProjectAiAnalysisTaskDO::getId, id)
                        .eq(ProjectAiAnalysisTaskDO::getStatus, expectedStatus));
    }

    default int updateSnapshotStatus(Long id, String executionToken, String expectedStatus,
                                     String status, String errorMessage) {
        return update(ProjectAiAnalysisTaskDO.builder()
                        .status(status)
                        .build(),
                new LambdaUpdateWrapper<ProjectAiAnalysisTaskDO>()
                        .set(ProjectAiAnalysisTaskDO::getErrorMessage, errorMessage)
                        .eq(ProjectAiAnalysisTaskDO::getId, id)
                        .eq(ProjectAiAnalysisTaskDO::getStatus, expectedStatus)
                        .eq(ProjectAiAnalysisTaskDO::getExecutionToken, executionToken));
    }

    default int updateStatusByIdAndStatus(Long id, String fromStatus, String toStatus) {
        return update(ProjectAiAnalysisTaskDO.builder()
                        .status(toStatus)
                        .build(),
                new LambdaUpdateWrapper<ProjectAiAnalysisTaskDO>()
                        .eq(ProjectAiAnalysisTaskDO::getId, id)
                        .eq(ProjectAiAnalysisTaskDO::getStatus, fromStatus));
    }

}
