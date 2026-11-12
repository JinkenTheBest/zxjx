package cn.iocoder.yudao.module.project.dal.mysql.report;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

/**
 * Project work report mapper.
 */
@Mapper
public interface ProjectWorkReportMapper extends BaseMapperX<ProjectWorkReportDO> {

    /** 仅用于已授权工序数量事实，跨历次报工人员汇总，保留租户与逻辑删除过滤。 */
    default List<ProjectWorkReportDO> selectEffectiveForQuantity(List<Long> taskIds, boolean forUpdate) {
        if (taskIds.isEmpty()) return Collections.emptyList();
        com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ProjectWorkReportDO> query = new LambdaQueryWrapperX<ProjectWorkReportDO>()
                .select(ProjectWorkReportDO::getId, ProjectWorkReportDO::getProcessTaskId, ProjectWorkReportDO::getCompletedQty)
                .in(ProjectWorkReportDO::getProcessTaskId, taskIds).eq(ProjectWorkReportDO::getStatus, "normal");
        if (forUpdate) query.last("FOR UPDATE");
        return cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils.executeIgnore(() -> selectList(query));
    }

    default List<ProjectWorkReportDO> selectMyProjectIds(Long reportUserId) {
        return selectList(new LambdaQueryWrapperX<ProjectWorkReportDO>()
                .select(ProjectWorkReportDO::getProjectId)
                .eq(ProjectWorkReportDO::getReportUserId, reportUserId)
                .groupBy(ProjectWorkReportDO::getProjectId));
    }

    default PageResult<ProjectWorkReportDO> selectPage(ProjectWorkReportPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectWorkReportDO>()
                .eqIfPresent(ProjectWorkReportDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectWorkReportDO::getProcessTaskId, reqVO.getProcessTaskId())
                .eqIfPresent(ProjectWorkReportDO::getReportUserId, reqVO.getReportUserId())
                .eqIfPresent(ProjectWorkReportDO::getReportDeptId, reqVO.getReportDeptId())
                .geIfPresent(ProjectWorkReportDO::getReportDate, reqVO.getReportDateBegin())
                .leIfPresent(ProjectWorkReportDO::getReportDate, reqVO.getReportDateEnd())
                .eqIfPresent(ProjectWorkReportDO::getStatus, reqVO.getStatus())
                .orderByDesc(ProjectWorkReportDO::getReportDate)
                .orderByDesc(ProjectWorkReportDO::getId));
    }

    default PageResult<ProjectWorkReportDO> selectMyPage(Long reportUserId, ProjectWorkReportPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectWorkReportDO>()
                .eq(ProjectWorkReportDO::getReportUserId, reportUserId)
                .eqIfPresent(ProjectWorkReportDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectWorkReportDO::getProcessTaskId, reqVO.getProcessTaskId())
                .eqIfPresent(ProjectWorkReportDO::getReportDeptId, reqVO.getReportDeptId())
                .geIfPresent(ProjectWorkReportDO::getReportDate, reqVO.getReportDateBegin())
                .leIfPresent(ProjectWorkReportDO::getReportDate, reqVO.getReportDateEnd())
                .eqIfPresent(ProjectWorkReportDO::getStatus, reqVO.getStatus())
                .orderByDesc(ProjectWorkReportDO::getReportDate)
                .orderByDesc(ProjectWorkReportDO::getId));
    }

    default ProjectWorkReportDO selectByIdAndReportUserId(Long id, Long reportUserId) {
        return selectOne(ProjectWorkReportDO::getId, id, ProjectWorkReportDO::getReportUserId, reportUserId);
    }

    default ProjectWorkReportDO selectByIdForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<ProjectWorkReportDO>()
                .eq(ProjectWorkReportDO::getId, id)
                .last("FOR UPDATE"));
    }

    default ProjectWorkReportDO selectByRequestId(String requestId) {
        return selectOne(ProjectWorkReportDO::getRequestId, requestId);
    }

    default ProjectWorkReportDO selectByRequestIdForUpdate(String requestId) {
        return selectOne(new LambdaQueryWrapperX<ProjectWorkReportDO>()
                .eq(ProjectWorkReportDO::getRequestId, requestId)
                .last("FOR UPDATE"));
    }

    default Long selectCountByReportDateAndStatus(LocalDate reportDate, String status) {
        return selectCount(new LambdaQueryWrapperX<ProjectWorkReportDO>()
                .eq(ProjectWorkReportDO::getReportDate, reportDate)
                .eq(ProjectWorkReportDO::getStatus, status));
    }

    default List<ProjectWorkReportDO> selectListForDashboardWorkHours(String status) {
        return selectList(new LambdaQueryWrapperX<ProjectWorkReportDO>()
                .eq(ProjectWorkReportDO::getStatus, status)
                .orderByAsc(ProjectWorkReportDO::getProjectId)
                .orderByAsc(ProjectWorkReportDO::getReportDeptId)
                .orderByAsc(ProjectWorkReportDO::getReportUserId));
    }

    default List<ProjectWorkReportDO> selectListByProjectIdsAndStatus(List<Long> projectIds, String status) {
        if (projectIds == null || projectIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ProjectWorkReportDO>()
                .select(ProjectWorkReportDO::getProjectId, ProjectWorkReportDO::getWorkHours)
                .in(ProjectWorkReportDO::getProjectId, projectIds)
                .eq(ProjectWorkReportDO::getStatus, status));
    }

}
