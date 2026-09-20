package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingCommandDedupDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueDO;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingCommandDedupMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingIssueMapper;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingDedupStatusEnum;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueItemDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueUpdateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingRequestHasher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_IDEMPOTENCY_IN_PROGRESS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ISSUE_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ISSUE_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED;

@Component
public class ProjectOutsourcingIssueDedupCoordinator {

    private static final String BUSINESS_TYPE = "OUTSOURCING_ISSUE";
    private static final String CREATE_ACTION = "CREATE_ISSUE";
    private static final String UPDATE_ACTION = "UPDATE_ISSUE";
    private static final String CONFIRM_ACTION = "CONFIRM_ISSUE";
    private static final String DELETE_ACTION = "DELETE_ISSUE";
    private static final String DRAFT = "DRAFT";
    private static final String CONFIRMED = "CONFIRMED";
    private static final String REVERSED = "REVERSED";
    private static final String DELETED = "DELETED";

    @Resource
    private ProjectOutsourcingCommandDedupMapper commandDedupMapper;
    @Resource
    private ProjectOutsourcingIssueMapper issueMapper;
    @Resource
    private ProjectOutsourcingRequestHasher requestHasher;

    public ProjectOutsourcingCommandDedupDO beginDraftCommand(String requestId, String action,
            Long issueId, String requestHash) {
        ProjectOutsourcingCommandDedupDO command = newPendingCommand(requestId, action, issueId, requestHash);
        try {
            requireSingleRow(commandDedupMapper.insert(command));
            requireGeneratedId(command.getId());
            return command;
        } catch (DuplicateKeyException ex) {
            ProjectOutsourcingCommandDedupDO existing =
                    commandDedupMapper.selectByRequestIdAndActionForUpdate(requestId, action);
            if (existing == null) {
                throw exception(OUTSOURCING_PERSISTENCE_FAILED);
            }
            validateExistingDraftCommand(existing, action, issueId, requestHash);
            return existing;
        }
    }

    public ProjectOutsourcingCommandDedupDO beginCommand(String requestId, String action, Long issueId,
            String requestHash, ProjectOutsourcingIssueDO visible) {
        ProjectOutsourcingCommandDedupDO command = newPendingCommand(requestId, action, issueId, requestHash);
        try {
            requireSingleRow(commandDedupMapper.insert(command));
            requireGeneratedId(command.getId());
            return command;
        } catch (DuplicateKeyException ex) {
            ProjectOutsourcingCommandDedupDO existing =
                    commandDedupMapper.selectByRequestIdAndActionForUpdate(requestId, action);
            if (existing == null) {
                throw exception(OUTSOURCING_PERSISTENCE_FAILED);
            }
            validateExistingCommand(existing, issueId, action, requestHash, visible);
            return existing;
        }
    }

    public ProjectOutsourcingCommandDedupDO beginDeleteCommand(String requestId, Long issueId,
            String requestHash) {
        ProjectOutsourcingCommandDedupDO command = newPendingCommand(
                requestId, DELETE_ACTION, issueId, requestHash);
        try {
            requireSingleRow(commandDedupMapper.insert(command));
            requireGeneratedId(command.getId());
            return command;
        } catch (DuplicateKeyException ex) {
            ProjectOutsourcingCommandDedupDO existing =
                    commandDedupMapper.selectByRequestIdAndActionForUpdate(requestId, DELETE_ACTION);
            if (existing == null) {
                throw exception(OUTSOURCING_PERSISTENCE_FAILED);
            }
            validateExistingDeleteCommand(existing, issueId, requestHash);
            return existing;
        }
    }

    public boolean isCompleted(ProjectOutsourcingCommandDedupDO command) {
        return ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus().equals(command.getStatus());
    }

    public void completeCommand(ProjectOutsourcingCommandDedupDO command, Long issueId, String status) {
        Map<String, Object> result = result(issueId, status);
        requireSingleRow(commandDedupMapper.updatePendingToSucceeded(command.getId(), issueId, issueId, result));
        command.setStatus(ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus());
        command.setResultId(issueId);
        command.setResultJson(result);
    }

    public void completeDraftCommand(ProjectOutsourcingCommandDedupDO command, Long issueId) {
        Map<String, Object> result = result(issueId, DRAFT);
        requireSingleRow(commandDedupMapper.updatePendingToSucceeded(command.getId(), issueId, issueId, result));
        command.setBusinessId(issueId);
        command.setStatus(ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus());
        command.setResultId(issueId);
        command.setResultJson(result);
    }

    public String hashCreate(ProjectOutsourcingIssueCreateDTO request, Long operatorUserId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("action", CREATE_ACTION);
        payload.put("operatorUserId", operatorUserId);
        payload.put("requestId", request.getRequestId());
        payload.put("issueNo", request.getIssueNo());
        payload.put("orderId", request.getOrderId());
        payload.put("remark", request.getRemark());
        payload.put("items", hashItems(request.getItems()));
        return requestHasher.hash(payload);
    }

    public String hashUpdate(ProjectOutsourcingIssueUpdateDTO request, Long operatorUserId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("action", UPDATE_ACTION);
        payload.put("operatorUserId", operatorUserId);
        payload.put("requestId", request.getRequestId());
        payload.put("issueId", request.getId());
        payload.put("remark", request.getRemark());
        payload.put("items", hashItems(request.getItems()));
        return requestHasher.hash(payload);
    }

    public String hashAction(Long issueId, String reason, Long operatorUserId, String action) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("action", action);
        payload.put("issueId", issueId);
        payload.put("operatorUserId", operatorUserId);
        payload.put("reason", reason);
        return requestHasher.hash(payload);
    }

    private ProjectOutsourcingCommandDedupDO newPendingCommand(String requestId, String action,
            Long issueId, String requestHash) {
        ProjectOutsourcingCommandDedupDO command = ProjectOutsourcingCommandDedupDO.builder()
                .requestId(requestId).action(action).businessType(BUSINESS_TYPE).businessId(issueId)
                .requestHash(requestHash).status(ProjectOutsourcingDedupStatusEnum.PENDING.getStatus()).build();
        command.setTenantId(TenantContextHolder.getRequiredTenantId());
        return command;
    }

    private void validateExistingDraftCommand(ProjectOutsourcingCommandDedupDO command, String action,
            Long issueId, String requestHash) {
        if (!BUSINESS_TYPE.equals(command.getBusinessType()) || !Objects.equals(action, command.getAction())
                || !Objects.equals(requestHash, command.getRequestHash())
                || UPDATE_ACTION.equals(action) && !Objects.equals(issueId, command.getBusinessId())) {
            throw exception(OUTSOURCING_IDEMPOTENCY_CONFLICT);
        }
        if (!isCompleted(command)) {
            throw exception(OUTSOURCING_IDEMPOTENCY_IN_PROGRESS);
        }
        Map<String, Object> result = command.getResultJson();
        Long resultId = command.getResultId();
        if (resultId == null || !Objects.equals(resultId, command.getBusinessId()) || result == null
                || !matchesLong(result.get("issueId"), resultId)
                || !DRAFT.equals(result.get("status"))) {
            throw exception(OUTSOURCING_IDEMPOTENCY_CONFLICT);
        }
    }

    private void validateExistingCommand(ProjectOutsourcingCommandDedupDO command, Long issueId,
            String action, String requestHash, ProjectOutsourcingIssueDO visible) {
        if (!BUSINESS_TYPE.equals(command.getBusinessType()) || !Objects.equals(issueId, command.getBusinessId())
                || !Objects.equals(requestHash, command.getRequestHash())) {
            throw exception(OUTSOURCING_IDEMPOTENCY_CONFLICT);
        }
        if (!isCompleted(command)) {
            throw exception(OUTSOURCING_IDEMPOTENCY_IN_PROGRESS);
        }
        ProjectOutsourcingIssueDO current = requireLockedIssue(issueId);
        requireSameIssueContext(visible, current);
        Map<String, Object> result = command.getResultJson();
        String expected = CONFIRM_ACTION.equals(action) ? CONFIRMED : REVERSED;
        if (!Objects.equals(issueId, command.getResultId()) || result == null
                || !matchesLong(result.get("issueId"), issueId)
                || !Objects.equals(expected, result.get("status"))) {
            throw exception(OUTSOURCING_IDEMPOTENCY_CONFLICT);
        }
    }

    private void validateExistingDeleteCommand(ProjectOutsourcingCommandDedupDO command, Long issueId,
            String requestHash) {
        if (!BUSINESS_TYPE.equals(command.getBusinessType())
                || !DELETE_ACTION.equals(command.getAction())
                || !Objects.equals(issueId, command.getBusinessId())
                || !Objects.equals(requestHash, command.getRequestHash())) {
            throw exception(OUTSOURCING_IDEMPOTENCY_CONFLICT);
        }
        if (!isCompleted(command)) {
            throw exception(OUTSOURCING_IDEMPOTENCY_IN_PROGRESS);
        }
        Map<String, Object> result = command.getResultJson();
        if (!Objects.equals(issueId, command.getResultId()) || result == null
                || !matchesLong(result.get("issueId"), issueId)
                || !DELETED.equals(result.get("status"))) {
            throw exception(OUTSOURCING_IDEMPOTENCY_CONFLICT);
        }
    }

    private List<Map<String, Object>> hashItems(List<ProjectOutsourcingIssueItemDTO> items) {
        List<Map<String, Object>> payload = new ArrayList<>();
        for (ProjectOutsourcingIssueItemDTO item : items) {
            Map<String, Object> itemPayload = new LinkedHashMap<>();
            itemPayload.put("orderItemId", item.getOrderItemId());
            itemPayload.put("quantity", item.getQuantity());
            itemPayload.put("sourceWarehouseCode", item.getSourceWarehouseCode());
            payload.add(itemPayload);
        }
        return payload;
    }

    private ProjectOutsourcingIssueDO requireLockedIssue(Long issueId) {
        ProjectOutsourcingIssueDO issue = issueMapper.selectByIdForUpdate(issueId);
        if (issue == null) {
            throw exception(OUTSOURCING_ISSUE_NOT_EXISTS);
        }
        return issue;
    }

    private void requireSameIssueContext(ProjectOutsourcingIssueDO visible, ProjectOutsourcingIssueDO locked) {
        if (!Objects.equals(visible.getOrderId(), locked.getOrderId())
                || !Objects.equals(visible.getProjectId(), locked.getProjectId())) {
            throw exception(OUTSOURCING_ISSUE_STATUS_INVALID);
        }
    }

    private boolean matchesLong(Object value, Long expected) {
        if (!(value instanceof Number) || expected == null) {
            return false;
        }
        try {
            return new BigDecimal(value.toString()).compareTo(BigDecimal.valueOf(expected)) == 0;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private Map<String, Object> result(Long issueId, String status) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("issueId", issueId);
        result.put("status", status);
        return result;
    }

    private void requireGeneratedId(Long id) {
        if (id == null) {
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
        }
    }

    private void requireSingleRow(int affectedRows) {
        if (affectedRows != 1) {
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
        }
    }

}
