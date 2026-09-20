package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiAnalysisCompleteReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiResultPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiResultRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisResultDO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisResultMapper;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAiTaskStatusEnum;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_TASK_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_TASK_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_APPLY_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.REPORT_CODE_UNSUPPORTED;

@Component
public class ProjectAiTaskLifecycleCoordinator {

    private static final String BIZ_TYPE_PROJECT = "project";
    private static final String BIZ_TYPE_COST_APPLY = "cost_apply";
    private static final String BIZ_TYPE_MATERIAL_REQUISITION = "material_requisition";
    private static final String BIZ_TYPE_INVENTORY = "inventory";
    private static final String BIZ_TYPE_REPORT = "report";

    private final ProjectAiAnalysisTaskMapper taskMapper;
    private final ProjectAiAnalysisResultMapper resultMapper;
    private final ProjectBaseMapper projectBaseMapper;
    private final ProjectCostApplyMapper costApplyMapper;
    private final ProjectMaterialRequisitionMapper requisitionMapper;
    private final ProjectMaterialMapper materialMapper;

    public ProjectAiTaskLifecycleCoordinator(ProjectAiAnalysisTaskMapper taskMapper,
            ProjectAiAnalysisResultMapper resultMapper, ProjectBaseMapper projectBaseMapper,
            ProjectCostApplyMapper costApplyMapper, ProjectMaterialRequisitionMapper requisitionMapper,
            ProjectMaterialMapper materialMapper) {
        this.taskMapper = taskMapper;
        this.resultMapper = resultMapper;
        this.projectBaseMapper = projectBaseMapper;
        this.costApplyMapper = costApplyMapper;
        this.requisitionMapper = requisitionMapper;
        this.materialMapper = materialMapper;
    }

    public Long createTask(ProjectAiTaskCreateReqVO reqVO) {
        return createTask(reqVO, Collections.emptyList());
    }

    public Long createTask(ProjectAiTaskCreateReqVO reqVO, Collection<Long> reportBizIds) {
        validateTaskTargetVisible(reqVO.getBizType(), reqVO.getBizId(), reportBizIds);
        String taskNo = buildTaskNo(reqVO.getBizType(), reqVO.getBizId(), reqVO.getTriggerType());
        ProjectAiAnalysisTaskDO existingTask = taskMapper.selectByTaskNo(taskNo);
        if (existingTask != null) {
            return existingTask.getId();
        }
        ProjectAiAnalysisTaskDO task = ProjectAiAnalysisTaskDO.builder()
                .taskNo(taskNo).bizType(reqVO.getBizType()).bizId(reqVO.getBizId())
                .triggerType(reqVO.getTriggerType()).status(ProjectAiTaskStatusEnum.PENDING.getStatus()).build();
        taskMapper.insert(task);
        return task.getId();
    }

    public ProjectAiTaskRespVO getTask(Long id) {
        return BeanUtils.toBean(validateTask(id), ProjectAiTaskRespVO.class);
    }

    public PageResult<ProjectAiAnalysisTaskDO> getTaskPage(ProjectAiTaskPageReqVO pageReqVO) {
        return taskMapper.selectPage(pageReqVO);
    }

    public Long completeTask(Long taskId, ProjectAiAnalysisCompleteReqVO reqVO) {
        ProjectAiAnalysisTaskDO task = validateTask(taskId);
        if (ProjectAiTaskStatusEnum.SUCCESS.getStatus().equals(task.getStatus())) {
            List<ProjectAiAnalysisResultDO> existingResults = resultMapper.selectListByTaskId(taskId);
            if (!existingResults.isEmpty()) {
                synchronizeCostApplyRisk(task);
                return existingResults.get(0).getId();
            }
            throw exception(AI_TASK_STATUS_INVALID);
        }
        if (!ProjectAiTaskStatusEnum.PENDING.getStatus().equals(task.getStatus())
                && !ProjectAiTaskStatusEnum.RUNNING.getStatus().equals(task.getStatus())) {
            throw exception(AI_TASK_STATUS_INVALID);
        }
        ProjectAiAnalysisResultDO result = ProjectAiAnalysisResultDO.builder()
                .taskId(task.getId()).bizType(task.getBizType()).bizId(task.getBizId())
                .riskLevel(reqVO.getRiskLevel()).summary(reqVO.getSummary()).resultJson(reqVO.getResultJson())
                .evidenceJson(reqVO.getEvidenceJson()).modelName(reqVO.getModelName()).build();
        resultMapper.insert(result);
        taskMapper.updateById(ProjectAiAnalysisTaskDO.builder().id(task.getId())
                .status(ProjectAiTaskStatusEnum.SUCCESS.getStatus()).errorMessage(null).build());
        synchronizeCostApplyRisk(task);
        return result.getId();
    }

    public void markTaskFailed(Long taskId, String errorMessage) {
        ProjectAiAnalysisTaskDO task = validateTask(taskId);
        if (!ProjectAiTaskStatusEnum.PENDING.getStatus().equals(task.getStatus())
                && !ProjectAiTaskStatusEnum.RUNNING.getStatus().equals(task.getStatus())) {
            throw exception(AI_TASK_STATUS_INVALID);
        }
        taskMapper.updateById(ProjectAiAnalysisTaskDO.builder().id(task.getId())
                .status(ProjectAiTaskStatusEnum.FAILED.getStatus()).errorMessage(errorMessage).build());
    }

    public ProjectAiResultRespVO getLatestResult(String bizType, Long bizId) {
        List<ProjectAiAnalysisResultDO> results = resultMapper.selectListByBiz(bizType, bizId);
        return results.isEmpty() ? null : BeanUtils.toBean(results.get(0), ProjectAiResultRespVO.class);
    }

    public PageResult<ProjectAiAnalysisResultDO> getResultPage(ProjectAiResultPageReqVO pageReqVO) {
        return resultMapper.selectPage(pageReqVO);
    }

    public ProjectBaseDO validateProjectExistsForUpdate(Long projectId) {
        ProjectBaseDO project = projectBaseMapper.selectByIdForUpdate(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return project;
    }

    public ProjectAiAnalysisTaskDO validateTaskEntity(Long taskId) {
        return validateTask(taskId);
    }

    public ProjectAiResultRespVO getExistingSuccessfulTaskResult(ProjectAiAnalysisTaskDO task) {
        if (!ProjectAiTaskStatusEnum.SUCCESS.getStatus().equals(task.getStatus())) {
            return null;
        }
        List<ProjectAiAnalysisResultDO> results = resultMapper.selectListByTaskId(task.getId());
        if (!results.isEmpty()) {
            synchronizeCostApplyRisk(task);
        }
        return results.isEmpty() ? null : BeanUtils.toBean(results.get(0), ProjectAiResultRespVO.class);
    }

    private void synchronizeCostApplyRisk(ProjectAiAnalysisTaskDO task) {
        if (!BIZ_TYPE_COST_APPLY.equals(task.getBizType())) {
            return;
        }
        // Results belong to this application version; never update another version in its chain.
        ProjectCostApplyDO costApply = costApplyMapper.selectByIdForUpdate(task.getBizId());
        if (costApply == null) {
            throw exception(COST_APPLY_NOT_EXISTS);
        }
        // Use the latest committed result, even when an older successful task is reused.
        ProjectAiAnalysisResultDO latest = resultMapper.selectOne(new LambdaQueryWrapperX<ProjectAiAnalysisResultDO>()
                .eq(ProjectAiAnalysisResultDO::getBizType, BIZ_TYPE_COST_APPLY)
                .eq(ProjectAiAnalysisResultDO::getBizId, task.getBizId())
                .orderByDesc(ProjectAiAnalysisResultDO::getId)
                .last("LIMIT 1 FOR UPDATE"));
        if (latest == null) {
            throw exception(AI_TASK_STATUS_INVALID);
        }
        String riskLevel = latest.getRiskLevel();
        if (!"normal".equals(riskLevel) && !"low".equals(riskLevel)
                && !"medium".equals(riskLevel) && !"high".equals(riskLevel)) {
            throw new IllegalStateException("费用 AI 评估结果缺少有效风险等级");
        }
        if (!Objects.equals(costApply.getAiRiskLevel(), latest.getRiskLevel())) {
            if (costApplyMapper.updateById(ProjectCostApplyDO.builder().id(costApply.getId())
                    .aiRiskLevel(latest.getRiskLevel()).build()) != 1) {
                throw exception(COST_APPLY_NOT_EXISTS);
            }
        }
    }

    private void validateTaskTargetVisible(String bizType, Long bizId, Collection<Long> reportBizIds) {
        if (BIZ_TYPE_PROJECT.equals(bizType)) {
            validateProjectExistsForUpdate(bizId);
            return;
        }
        if (BIZ_TYPE_COST_APPLY.equals(bizType)) {
            validateCostApply(bizId);
            return;
        }
        if (BIZ_TYPE_MATERIAL_REQUISITION.equals(bizType)) {
            validateMaterialRequisition(bizId);
            return;
        }
        if (BIZ_TYPE_INVENTORY.equals(bizType)) {
            validateMaterial(bizId);
            return;
        }
        if (BIZ_TYPE_REPORT.equals(bizType)) {
            if (bizId == null || !reportBizIds.contains(bizId)) {
                throw exception(REPORT_CODE_UNSUPPORTED);
            }
            return;
        }
        throw new IllegalArgumentException("Unsupported AI task bizType: " + bizType);
    }

    public ProjectCostApplyDO validateCostApply(Long id) {
        ProjectCostApplyDO value = costApplyMapper.selectById(id);
        if (value == null) throw exception(COST_APPLY_NOT_EXISTS);
        return value;
    }

    public ProjectMaterialRequisitionDO validateMaterialRequisition(Long id) {
        ProjectMaterialRequisitionDO value = requisitionMapper.selectById(id);
        if (value == null) throw exception(MATERIAL_REQUISITION_NOT_EXISTS);
        return value;
    }

    public ProjectMaterialDO validateMaterial(Long id) {
        ProjectMaterialDO value = materialMapper.selectById(id);
        if (value == null) throw exception(MATERIAL_NOT_EXISTS);
        return value;
    }

    private ProjectAiAnalysisTaskDO validateTask(Long id) {
        ProjectAiAnalysisTaskDO task = taskMapper.selectById(id);
        if (task == null) throw exception(AI_TASK_NOT_EXISTS);
        return task;
    }

    private String buildTaskNo(String bizType, Long bizId, String triggerType) {
        return "AI-" + bizType + "-" + bizId + "-" + triggerType;
    }
}
