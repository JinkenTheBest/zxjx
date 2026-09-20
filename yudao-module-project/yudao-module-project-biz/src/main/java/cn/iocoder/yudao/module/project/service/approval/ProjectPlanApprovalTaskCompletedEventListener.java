package cn.iocoder.yudao.module.project.service.approval;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.bpm.api.event.BpmTaskCompletedEvent;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalService;
import org.springframework.context.ApplicationListener;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

import static cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnModelConstants.START_USER_NODE_ID;

/**
 * 计划审批普通用户节点完成监听器。
 *
 * <p>该监听器只负责识别计划审批流程并转发节点完成事实，业务状态和幂等由计划审批服务处理。</p>
 */
@Component
public class ProjectPlanApprovalTaskCompletedEventListener implements ApplicationListener<BpmTaskCompletedEvent> {

    @Resource
    private ProjectPlanApprovalService projectPlanApprovalService;
    @Resource
    private ProjectApplicationProcessConfigService projectApplicationProcessConfigService;

    @Override
    public void onApplicationEvent(BpmTaskCompletedEvent event) {
        if (StrUtil.equals(START_USER_NODE_ID, event.getTaskDefinitionKey())) {
            return;
        }
        if (!matchesPlanApprovalProcess(event.getProcessDefinitionKey())) {
            return;
        }
        projectPlanApprovalService.markFirstApprovalNodeCompleted(event.getProcessInstanceId(), event.getTaskId(),
                event.getTaskDefinitionKey(), parseTenantId(event.getTenantId()), event.getCompletedAt());
    }

    private boolean matchesPlanApprovalProcess(String processDefinitionKey) {
        return projectApplicationProcessConfigService.matchesPlanApprovalProcessKey(processDefinitionKey);
    }

    private Long parseTenantId(String tenantId) {
        if (StrUtil.isBlank(tenantId)) {
            throw new IllegalArgumentException("BpmTaskCompletedEvent tenantId cannot be blank");
        }
        try {
            return Long.valueOf(tenantId.trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("BpmTaskCompletedEvent tenantId must be numeric: " + tenantId, ex);
        }
    }

}
