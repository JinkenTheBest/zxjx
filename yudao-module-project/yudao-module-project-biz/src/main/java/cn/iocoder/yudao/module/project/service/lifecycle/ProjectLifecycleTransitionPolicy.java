package cn.iocoder.yudao.module.project.service.lifecycle;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import org.springframework.stereotype.Component;
import cn.iocoder.yudao.module.project.enums.ProjectTypeEnum;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_PRECONDITION_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_TRANSITION_INVALID;

@Component
public class ProjectLifecycleTransitionPolicy {

    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = new HashMap<>();

    static {
        allow(ProjectMainStatusEnum.DRAFT, ProjectMainStatusEnum.OPENED);
        allow(ProjectMainStatusEnum.OPENED, ProjectMainStatusEnum.TECHNICAL_PREPARING);
        allow(ProjectMainStatusEnum.TECHNICAL_PREPARING, ProjectMainStatusEnum.TECHNICAL_CONFIRMED);
        allow(ProjectMainStatusEnum.TECHNICAL_CONFIRMED, ProjectMainStatusEnum.PENDING_DISPATCH);
        allow(ProjectMainStatusEnum.PENDING_DISPATCH, ProjectMainStatusEnum.DISPATCHED);
        allow(ProjectMainStatusEnum.DISPATCHED, ProjectMainStatusEnum.PRODUCING);
        allow(ProjectMainStatusEnum.PRODUCING, ProjectMainStatusEnum.PENDING_ACCEPTANCE);
        allow(ProjectMainStatusEnum.PENDING_ACCEPTANCE, ProjectMainStatusEnum.PENDING_INBOUND,
                ProjectMainStatusEnum.PARTIAL_INBOUND, ProjectMainStatusEnum.PENDING_OUTBOUND,
                ProjectMainStatusEnum.REWORKING);
        allow(ProjectMainStatusEnum.REWORKING, ProjectMainStatusEnum.PENDING_ACCEPTANCE);
        allow(ProjectMainStatusEnum.PENDING_INBOUND, ProjectMainStatusEnum.PARTIAL_INBOUND,
                ProjectMainStatusEnum.PENDING_OUTBOUND);
        allow(ProjectMainStatusEnum.PARTIAL_INBOUND, ProjectMainStatusEnum.PENDING_INBOUND,
                ProjectMainStatusEnum.PENDING_OUTBOUND);
        allow(ProjectMainStatusEnum.PENDING_OUTBOUND, ProjectMainStatusEnum.PARTIAL_OUTBOUND,
                ProjectMainStatusEnum.DELIVERED, ProjectMainStatusEnum.PARTIAL_INBOUND,
                ProjectMainStatusEnum.PENDING_INBOUND);
        allow(ProjectMainStatusEnum.PARTIAL_OUTBOUND, ProjectMainStatusEnum.PENDING_OUTBOUND,
                ProjectMainStatusEnum.DELIVERED);
        allow(ProjectMainStatusEnum.DELIVERED, ProjectMainStatusEnum.PARTIAL_OUTBOUND,
                ProjectMainStatusEnum.PENDING_OUTBOUND, ProjectMainStatusEnum.WARRANTY);
        allow(ProjectMainStatusEnum.WARRANTY, ProjectMainStatusEnum.COMPLETED);
    }

    public void validate(ProjectBaseDO project, ProjectLifecycleTransitionReqDTO reqDTO) {
        String currentStatus = project.getStatus();
        String targetStatus = reqDTO.getTargetStatus();
        if (!ProjectMainStatusEnum.isValid(currentStatus) || !ProjectMainStatusEnum.isValid(targetStatus)
                || StrUtil.equals(currentStatus, targetStatus)) {
            throw exception(PROJECT_STATUS_TRANSITION_INVALID);
        }
        if (isReasonRequired(targetStatus)) {
            if (StrUtil.isBlank(reqDTO.getReason())) {
                throw exception(PROJECT_STATUS_PRECONDITION_FAILED);
            }
            if (!isTerminalStatus(currentStatus)) {
                return;
            }
        }
        if (ProjectTypeEnum.REPAIR.getType().equals(project.getProjectType())
                && StrUtil.equalsAny(targetStatus, ProjectMainStatusEnum.OPENED.getStatus(),
                ProjectMainStatusEnum.TECHNICAL_PREPARING.getStatus(), ProjectMainStatusEnum.TECHNICAL_CONFIRMED.getStatus(),
                ProjectMainStatusEnum.PENDING_DISPATCH.getStatus(), ProjectMainStatusEnum.DISPATCHED.getStatus())) {
            throw exception(PROJECT_STATUS_TRANSITION_INVALID);
        }
        if (ProjectTypeEnum.REPAIR.getType().equals(project.getProjectType())
                && "product_inbound_reconcile".equals(reqDTO.getActionType())) {
            String partialInbound = ProjectMainStatusEnum.PARTIAL_INBOUND.getStatus();
            String partialOutbound = ProjectMainStatusEnum.PARTIAL_OUTBOUND.getStatus();
            // 已有出库的维修项目补齐或冲销末批入库时，按有效入库量回算。
            if ((partialInbound.equals(currentStatus) && partialOutbound.equals(targetStatus))
                    || (partialOutbound.equals(currentStatus) && partialInbound.equals(targetStatus))) {
                return;
            }
        }
        if (!ALLOWED_TRANSITIONS.getOrDefault(currentStatus, new HashSet<>()).contains(targetStatus)) {
            throw exception(PROJECT_STATUS_TRANSITION_INVALID);
        }
    }

    private static void allow(ProjectMainStatusEnum from, ProjectMainStatusEnum... targets) {
        Set<String> targetStatuses = ALLOWED_TRANSITIONS.computeIfAbsent(from.getStatus(), key -> new HashSet<>());
        Arrays.stream(targets)
                .map(ProjectMainStatusEnum::getStatus)
                .forEach(targetStatuses::add);
    }

    private static boolean isReasonRequired(String status) {
        return StrUtil.equalsAny(status, ProjectMainStatusEnum.CANCELLED.getStatus(),
                ProjectMainStatusEnum.VOIDED.getStatus());
    }

    private static boolean isTerminalStatus(String status) {
        return StrUtil.equalsAny(status, ProjectMainStatusEnum.CANCELLED.getStatus(),
                ProjectMainStatusEnum.VOIDED.getStatus(), ProjectMainStatusEnum.COMPLETED.getStatus());
    }

}
