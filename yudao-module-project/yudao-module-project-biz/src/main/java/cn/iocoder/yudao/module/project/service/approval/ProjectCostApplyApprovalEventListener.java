package cn.iocoder.yudao.module.project.service.approval;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.bpm.api.event.BpmProcessInstanceStatusEvent;
import cn.iocoder.yudao.module.bpm.enums.task.BpmProcessInstanceStatusEnum;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostApplyServiceImpl;
import org.springframework.context.ApplicationListener;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Objects;

@Component
public class ProjectCostApplyApprovalEventListener implements ApplicationListener<BpmProcessInstanceStatusEvent> {

    @Resource
    private ProjectApplicationApprovalService projectApplicationApprovalService;
    @Resource
    private ProjectApplicationProcessConfigService projectApplicationProcessConfigService;

    @Override
    public void onApplicationEvent(BpmProcessInstanceStatusEvent event) {
        if (StrUtil.startWith(event.getBusinessKey(), "inbound_reversal:") || StrUtil.startWith(event.getBusinessKey(), "stock_cost_adjustment:")) {
            return;
        }
        if (!matchesProcessDefinitionKey(event.getProcessDefinitionKey())) {
            return;
        }
        onEvent(event);
    }

    private void onEvent(BpmProcessInstanceStatusEvent event) {
        if (Objects.equals(BpmProcessInstanceStatusEnum.APPROVE.getStatus(), event.getStatus())) {
            projectApplicationApprovalService.approveCostApply(event.getId(), event.getOperatorUserId(),
                    event.getOriginalReason());
            return;
        }
        if (Objects.equals(BpmProcessInstanceStatusEnum.REJECT.getStatus(), event.getStatus())) {
            projectApplicationApprovalService.rejectCostApply(event.getId(), event.getOperatorUserId(),
                    event.getOriginalReason());
        }
    }

    private boolean matchesProcessDefinitionKey(String processDefinitionKey) {
        if (StrUtil.equals(processDefinitionKey, ProjectCostApplyServiceImpl.PROCESS_KEY)) {
            return true;
        }
        return projectApplicationProcessConfigService.matchesCostApplyProcessKey(processDefinitionKey);
    }

}
