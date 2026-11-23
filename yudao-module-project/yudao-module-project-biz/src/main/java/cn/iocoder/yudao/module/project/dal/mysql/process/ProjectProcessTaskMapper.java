package cn.iocoder.yudao.module.project.dal.mysql.process;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTaskPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.enums.ProjectProcessTaskCategoryEnum;
import com.baomidou.mybatisplus.core.plugins.IgnoreStrategy;
import com.baomidou.mybatisplus.core.plugins.InterceptorIgnoreHelper;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.ResultMap;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * Project process task mapper.
 */
@Mapper
public interface ProjectProcessTaskMapper extends BaseMapperX<ProjectProcessTaskDO> {

    String TASK_COLUMNS = "id, project_id, template_id, template_item_id, process_code, process_name, "
            + "sort_no, weight_percent, initial_labor_amount, tax_rate, net_initial_labor_amount, target_qty, owner_dept_id, owner_user_id, status, progress_percent, "
            + "start_time, finish_time, plan_start_date, plan_finish_date, custom_data, remark, "
            + "tenant_id, create_time, update_time, "
            + "creator, updater, deleted";

    /** 仅供已经通过交接记录授权校验的关联工序名称查询，保留租户与逻辑删除过滤。 */
    default List<ProjectProcessTaskDO> selectNamesByAuthorizedIds(Collection<Long> taskIds) {
        if (taskIds == null || taskIds.isEmpty()) return Collections.emptyList();
        return DataPermissionUtils.executeIgnore(
                () -> selectList(new LambdaQueryWrapperX<ProjectProcessTaskDO>()
                        .select(ProjectProcessTaskDO::getId, ProjectProcessTaskDO::getProcessName)
                        .in(ProjectProcessTaskDO::getId, taskIds)));
    }

    default ProjectProcessTaskDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectProcessTaskDO::getId, id);
    }

    /** 已授权报工的关联展示；改派不隐藏旧报工的工序状态，保留租户与删除过滤。 */
    default List<ProjectProcessTaskDO> selectFactsByAuthorizedReportTaskIds(Collection<Long> taskIds) {
        if (taskIds == null || taskIds.isEmpty()) return Collections.emptyList();
        return DataPermissionUtils.executeIgnore(() -> selectList(new LambdaQueryWrapperX<ProjectProcessTaskDO>()
                .select(ProjectProcessTaskDO::getId, ProjectProcessTaskDO::getProcessName,
                        ProjectProcessTaskDO::getStatus, ProjectProcessTaskDO::getProgressPercent)
                .in(ProjectProcessTaskDO::getId, taskIds)));
    }

    /** 仅由已通过原报工查询范围的 taskId 进入；改派不抹去历史贡献，保留租户及删除过滤。 */
    default List<ProjectProcessTaskDO> selectQuantityFactsByAuthorizedReportTaskIds(Collection<Long> taskIds) {
        if (taskIds == null || taskIds.isEmpty()) return Collections.emptyList();
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return DataPermissionUtils.executeIgnore(() -> selectList(new LambdaQueryWrapperX<ProjectProcessTaskDO>()
                .select(ProjectProcessTaskDO::getId, ProjectProcessTaskDO::getProjectId,
                        ProjectProcessTaskDO::getProcessCode, ProjectProcessTaskDO::getProcessName,
                        ProjectProcessTaskDO::getSortNo, ProjectProcessTaskDO::getStatus,
                        ProjectProcessTaskDO::getTargetQty)
                .eq(ProjectProcessTaskDO::getTenantId, tenantId)
                .in(ProjectProcessTaskDO::getId, taskIds)));
    }

    default ProjectProcessTaskDO selectByIdForHandoverReviewForUpdate(Long id) {
        return selectByIdForHandoverReviewForUpdate(id, TenantContextHolder.getRequiredTenantId());
    }

    @InterceptorIgnore(tenantLine = "true", dataPermission = "true")
    @Select("SELECT " + TASK_COLUMNS + " FROM project_process_task "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND deleted = 0 FOR UPDATE")
    @Results(id = "projectProcessTaskResultMap", value =
            @Result(column = "custom_data", property = "customData", typeHandler = JacksonTypeHandler.class))
    ProjectProcessTaskDO selectByIdForHandoverReviewForUpdate(@Param("id") Long id,
                                                               @Param("tenantId") Long tenantId);

    default int updateForHandoverReview(ProjectProcessTaskDO task) {
        return updateForHandoverReview(task.getId(), task.getStatus(), task.getProgressPercent(),
                task.getFinishTime(), task.getUpdater(), TenantContextHolder.getRequiredTenantId());
    }

    @InterceptorIgnore(tenantLine = "true", dataPermission = "true")
    @Update({"<script>",
            "UPDATE project_process_task SET status = #{status}",
            "<if test='progressPercent != null'>, progress_percent = #{progressPercent}</if>",
            "<if test='finishTime != null'>, finish_time = #{finishTime}</if>",
            ", updater = #{updater}",
            "WHERE id = #{id} AND tenant_id = #{tenantId} AND deleted = 0",
            "</script>"})
    int updateForHandoverReview(@Param("id") Long id, @Param("status") String status,
                                @Param("progressPercent") BigDecimal progressPercent,
                                @Param("finishTime") LocalDateTime finishTime,
                                @Param("updater") String updater,
                                @Param("tenantId") Long tenantId);

    default ProjectProcessTaskDO selectNextTask(ProjectProcessTaskDO task) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectNextTaskForUpdate(task.getProjectId(), task.getSortNo(), task.getId(), tenantId));
    }

    @Select("SELECT " + TASK_COLUMNS + " FROM project_process_task "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "AND (sort_no > #{sortNo} OR (sort_no = #{sortNo} AND id > #{id})) "
            + "ORDER BY sort_no ASC, id ASC LIMIT 1 FOR UPDATE")
    @ResultMap("projectProcessTaskResultMap")
    ProjectProcessTaskDO selectNextTaskForUpdate(@Param("projectId") Long projectId,
                                                  @Param("sortNo") Integer sortNo,
                                                  @Param("id") Long id,
                                                  @Param("tenantId") Long tenantId);

    default ProjectProcessTaskDO selectPreviousTask(ProjectProcessTaskDO task) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectPreviousTaskForShareNowait(
                        task.getProjectId(), task.getSortNo(), task.getId(), tenantId));
    }

    @Select("SELECT " + TASK_COLUMNS + " FROM project_process_task "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "AND (sort_no < #{sortNo} OR (sort_no = #{sortNo} AND id < #{id})) "
            + "ORDER BY sort_no DESC, id DESC LIMIT 1 FOR SHARE NOWAIT")
    @ResultMap("projectProcessTaskResultMap")
    ProjectProcessTaskDO selectPreviousTaskForShareNowait(@Param("projectId") Long projectId,
                                                           @Param("sortNo") Integer sortNo,
                                                           @Param("id") Long id,
                                                           @Param("tenantId") Long tenantId);

    default List<ProjectProcessTaskDO> selectListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ProjectProcessTaskDO>()
                .eq(ProjectProcessTaskDO::getProjectId, projectId)
                .orderByAsc(ProjectProcessTaskDO::getSortNo)
                .orderByAsc(ProjectProcessTaskDO::getId));
    }

    /** 只用于已授权项目的数量冻结判断，不能被工序负责人范围缩小；保留租户与删除过滤。 */
    default List<ProjectProcessTaskDO> selectGeneratedProjectIds(Collection<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) return Collections.emptyList();
        return DataPermissionUtils.executeIgnore(() -> selectList(new LambdaQueryWrapperX<ProjectProcessTaskDO>()
                .select(ProjectProcessTaskDO::getProjectId).in(ProjectProcessTaskDO::getProjectId, projectIds)
                .groupBy(ProjectProcessTaskDO::getProjectId)));
    }

    /** 写流程已持有项目锁；当前读避免报工幂等检查提前建立的RR快照覆盖最新进度。 */
    default List<ProjectProcessTaskDO> selectListByProjectIdForProgressCurrent(Long projectId) {
        return DataPermissionUtils.executeIgnore(() -> selectList(new LambdaQueryWrapperX<ProjectProcessTaskDO>()
                .eq(ProjectProcessTaskDO::getProjectId, projectId).last("FOR UPDATE")));
    }

    default List<ProjectProcessTaskDO> selectListByProjectIdForProgress(Long projectId) {
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().dataPermission(true).build(),
                () -> selectList(new LambdaQueryWrapperX<ProjectProcessTaskDO>()
                        .eq(ProjectProcessTaskDO::getProjectId, projectId)
                        .orderByAsc(ProjectProcessTaskDO::getSortNo)
                        .orderByAsc(ProjectProcessTaskDO::getId)));
    }

    default List<ProjectProcessTaskDO> selectListByProjectIdForQualityTrace(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ProjectProcessTaskDO>()
                .eq(ProjectProcessTaskDO::getProjectId, projectId)
                .orderByAsc(ProjectProcessTaskDO::getSortNo)
                .orderByAsc(ProjectProcessTaskDO::getId)
                .last("LIMIT 10001"));
    }

    default ProjectProcessTaskDO selectFinalTaskByProjectIdForShareNowait(Long projectId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectFinalTaskByProjectIdForShareNowait(projectId, tenantId));
    }

    @Select("SELECT " + TASK_COLUMNS + " FROM project_process_task "
            + "WHERE project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "ORDER BY sort_no DESC, id DESC LIMIT 1 FOR SHARE NOWAIT")
    @ResultMap("projectProcessTaskResultMap")
    ProjectProcessTaskDO selectFinalTaskByProjectIdForShareNowait(@Param("projectId") Long projectId,
                                                                   @Param("tenantId") Long tenantId);

    default List<ProjectProcessTaskDO> selectListByProjectIdAndTemplateId(Long projectId, Long templateId) {
        return selectList(new LambdaQueryWrapperX<ProjectProcessTaskDO>()
                .eq(ProjectProcessTaskDO::getProjectId, projectId)
                .eq(ProjectProcessTaskDO::getTemplateId, templateId)
                .orderByAsc(ProjectProcessTaskDO::getSortNo)
                .orderByAsc(ProjectProcessTaskDO::getId));
    }

    default PageResult<ProjectProcessTaskDO> selectPage(ProjectProcessTaskPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectProcessTaskDO>()
                .eqIfPresent(ProjectProcessTaskDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectProcessTaskDO::getStatus, reqVO.getStatus())
                .likeIfPresent(ProjectProcessTaskDO::getProcessCode, reqVO.getProcessCode())
                .likeIfPresent(ProjectProcessTaskDO::getProcessName, reqVO.getProcessName())
                .last("ORDER BY CASE WHEN status = 'finished' THEN 1 ELSE 0 END, sort_no ASC, id DESC"));
    }

    default PageResult<ProjectProcessTaskDO> selectMyPage(Long ownerUserId, ProjectProcessTaskPageReqVO reqVO) {
        LambdaQueryWrapperX<ProjectProcessTaskDO> query = new LambdaQueryWrapperX<ProjectProcessTaskDO>()
                .eq(ProjectProcessTaskDO::getOwnerUserId, ownerUserId)
                .eqIfPresent(ProjectProcessTaskDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectProcessTaskDO::getStatus, reqVO.getStatus())
                .likeIfPresent(ProjectProcessTaskDO::getProcessCode, reqVO.getProcessCode())
                .likeIfPresent(ProjectProcessTaskDO::getProcessName, reqVO.getProcessName());
        ProjectProcessTaskCategoryEnum category = ProjectProcessTaskCategoryEnum.valueOfCategory(reqVO.getCategory());
        if (category != null) {
            query.in(ProjectProcessTaskDO::getStatus, category.getStatuses());
        }
        return selectPage(reqVO, query
                .orderByAsc(ProjectProcessTaskDO::getSortNo)
                .orderByDesc(ProjectProcessTaskDO::getId));
    }

    default List<ProjectProcessTaskDO> selectMyProjectIds(Long ownerUserId) {
        return selectList(new LambdaQueryWrapperX<ProjectProcessTaskDO>()
                .select(ProjectProcessTaskDO::getProjectId)
                .eq(ProjectProcessTaskDO::getOwnerUserId, ownerUserId)
                .groupBy(ProjectProcessTaskDO::getProjectId));
    }

    default ProjectProcessTaskDO selectByIdAndOwnerUserId(Long id, Long ownerUserId) {
        return selectOne(new LambdaQueryWrapperX<ProjectProcessTaskDO>()
                .eq(ProjectProcessTaskDO::getId, id)
                .eq(ProjectProcessTaskDO::getOwnerUserId, ownerUserId));
    }

    default List<ProjectProcessTaskDO> selectListForDashboardSummary() {
        return selectList(new LambdaQueryWrapperX<ProjectProcessTaskDO>());
    }

}
