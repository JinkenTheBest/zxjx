package cn.iocoder.yudao.module.project.service.approval;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.project.enums.ProjectApplicationActionEnum;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.APPLICATION_OWNER_ONLY;

/** 三类正式申请共用的确定性动作规则。 */
@Component
public class ProjectApplicationActionPolicy {

    public Set<ProjectApplicationActionEnum> availableActions(Long loginUserId, String creator, String status,
            Boolean latestFlag, boolean approvalNodeCompleted, boolean supportsChange) {
        if (!isOwner(loginUserId, creator) || !Boolean.TRUE.equals(latestFlag)) {
            return Collections.emptySet();
        }
        if (ProjectApprovalStatusEnum.DRAFT.getStatus().equals(status)) {
            return EnumSet.of(ProjectApplicationActionEnum.EDIT, ProjectApplicationActionEnum.SUBMIT,
                    ProjectApplicationActionEnum.DELETE);
        }
        if (isProcessing(status) && !approvalNodeCompleted) {
            return EnumSet.of(ProjectApplicationActionEnum.WITHDRAW);
        }
        if (supportsChange && isApproved(status)) {
            return EnumSet.of(ProjectApplicationActionEnum.CHANGE);
        }
        return Collections.emptySet();
    }

    public void assertOwner(Long loginUserId, String creator) {
        if (!isOwner(loginUserId, creator)) {
            throw exception(APPLICATION_OWNER_ONLY);
        }
    }

    public boolean isOwner(Long loginUserId, String creator) {
        if (loginUserId == null || StrUtil.isBlank(creator)) {
            return false;
        }
        try {
            return loginUserId.equals(Long.valueOf(creator.trim()));
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private boolean isProcessing(String status) {
        return ProjectApprovalStatusEnum.SUBMITTED.getStatus().equals(status)
                || ProjectApprovalStatusEnum.PROCESSING.getStatus().equals(status);
    }

    private boolean isApproved(String status) {
        return ProjectApprovalStatusEnum.APPROVED.getStatus().equals(status)
                || ProjectApprovalStatusEnum.CONFIRMED.getStatus().equals(status);
    }
}
