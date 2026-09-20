package cn.iocoder.yudao.module.project.service.approval;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import org.flowable.engine.HistoryService;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnModelConstants.START_USER_NODE_ID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.APPLICATION_APPROVAL_PROGRESS_QUERY_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.APPLICATION_WITHDRAW_NODE_PROCESSED;

/** 只读查询项目申请是否已有审批用户任务完成。 */
@Service
public class ProjectApplicationApprovalProgressService {

    @Resource
    private HistoryService historyService;

    public Set<String> getProcessInstancesWithCompletedApprovalTask(Collection<String> processInstanceIds) {
        if (CollUtil.isEmpty(processInstanceIds)) {
            return Collections.emptySet();
        }
        List<String> ids = processInstanceIds.stream().filter(StrUtil::isNotBlank).distinct()
                .collect(Collectors.toList());
        if (ids.isEmpty()) {
            return Collections.emptySet();
        }
        try {
            return historyService.createHistoricTaskInstanceQuery().processInstanceIdIn(ids).finished().list().stream()
                    .filter(task -> !START_USER_NODE_ID.equals(task.getTaskDefinitionKey()))
                    .map(task -> task.getProcessInstanceId())
                    .collect(Collectors.toSet());
        } catch (RuntimeException ex) {
            throw exception(APPLICATION_APPROVAL_PROGRESS_QUERY_FAILED);
        }
    }

    public boolean hasCompletedApprovalTask(String processInstanceId) {
        if (StrUtil.isBlank(processInstanceId)) {
            return false;
        }
        return getProcessInstancesWithCompletedApprovalTask(Collections.singleton(processInstanceId))
                .contains(processInstanceId);
    }

    public void assertNoCompletedApprovalTask(String processInstanceId) {
        if (hasCompletedApprovalTask(processInstanceId)) {
            throw exception(APPLICATION_WITHDRAW_NODE_PROCESSED);
        }
    }
}
