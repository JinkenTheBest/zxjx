package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectDispatchActionEnum;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchHistoryService;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchRecordReqDTO;
import cn.iocoder.yudao.module.project.service.labor.ProjectProcessLaborService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleTransitionReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** 模板负责人即派工；调用方持有项目锁并负责技术/工序操作权限校验。 */
@Service
public class ProjectTemplateDispatchService {
    @Resource
    private ProjectDispatchHistoryService historyService;
    @Resource
    private ProjectLifecycleService lifecycleService;
    @Resource
    private ProjectOperationLogService operationLogService;
    @Resource
    private ProjectProcessLaborService processLaborService;

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void synchronize(ProjectBaseDO project, ProjectProcessTaskDO task, Long operatorUserId,
            boolean processFlow) {
        if (task.getTemplateId() == null || task.getOwnerUserId() == null || task.getOwnerDeptId() == null) {
            return;
        }
        if (operatorUserId == null || task.getId() == null || !project.getId().equals(task.getProjectId())) {
            throw new IllegalArgumentException("模板派工项目、工序或操作人无效");
        }
        String reason = processFlow ? "补齐历史模板工序派工" : "从模板生成工序自动派工";
        if (!historyService.hasEffectiveDispatchHistory(task.getId(), task.getOwnerDeptId(), task.getOwnerUserId())) {
            if (!processFlow) {
                processLaborService.preserveInitial(task);
            }
            Map<String, Object> after = new LinkedHashMap<>();
            after.put("id", task.getId());
            after.put("projectId", task.getProjectId());
            after.put("templateId", task.getTemplateId());
            after.put("initialLaborAmount", task.getInitialLaborAmount());
            after.put("taxRate", task.getTaxRate());
            after.put("netInitialLaborAmount", task.getNetInitialLaborAmount());
            after.put("ownerDeptId", task.getOwnerDeptId());
            after.put("ownerUserId", task.getOwnerUserId());
            after.put("status", task.getStatus());
            Long historyId = historyService.recordDispatch(ProjectDispatchRecordReqDTO.builder()
                    .projectId(project.getId()).processTaskId(task.getId())
                    .actionType(ProjectDispatchActionEnum.DISPATCH.getAction())
                    .toOwnerDeptId(task.getOwnerDeptId()).toOwnerUserId(task.getOwnerUserId())
                    .transferProgress(task.getProgressPercent()).operatorUserId(operatorUserId).reason(reason)
                    .beforeSnapshot(Collections.emptyMap()).afterSnapshot(after).build());
            after.put("dispatchHistoryId", historyId);
            operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                    .objectCode("project_process_task").bizId(task.getId()).projectId(project.getId())
                    .actionType("process_task_assign").actionName("模板工序派工")
                    .operatorUserId(operatorUserId).reason(reason)
                    .beforeSnapshot(Collections.emptyMap()).afterSnapshot(after).build());
        }
        if (ProjectMainStatusEnum.TECHNICAL_CONFIRMED.getStatus().equals(project.getStatus())) {
            transition(project, ProjectMainStatusEnum.PENDING_DISPATCH, operatorUserId, reason, processFlow);
        }
        if (ProjectMainStatusEnum.PENDING_DISPATCH.getStatus().equals(project.getStatus())) {
            transition(project, ProjectMainStatusEnum.DISPATCHED, operatorUserId, reason, processFlow);
        }
    }

    private void transition(ProjectBaseDO project, ProjectMainStatusEnum target, Long operatorUserId,
            String reason, boolean processFlow) {
        ProjectLifecycleTransitionReqDTO request = ProjectLifecycleTransitionReqDTO.builder()
                .projectId(project.getId()).targetStatus(target.getStatus())
                .actionType("template_dispatch").actionName("模板派工状态同步")
                .reason(reason).operatorUserId(operatorUserId).build();
        if (processFlow) lifecycleService.transitionForProcessFlow(request);
        else lifecycleService.transition(request);
        project.setStatus(target.getStatus());
    }
}
