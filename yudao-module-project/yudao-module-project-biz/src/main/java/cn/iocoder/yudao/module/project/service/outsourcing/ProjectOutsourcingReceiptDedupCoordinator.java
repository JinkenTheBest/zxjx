package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingCommandDedupDO;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingCommandDedupMapper;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingDedupStatusEnum;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingConsumptionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptItemDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptUpdateDTO;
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
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED;

@Component
public class ProjectOutsourcingReceiptDedupCoordinator {

    private static final String BUSINESS_TYPE = "OUTSOURCING_RECEIPT";
    private static final String UPDATE_ACTION = "UPDATE_RECEIPT";
    private static final String DELETE_ACTION = "DELETE_RECEIPT";
    private static final String DRAFT = "DRAFT";
    private static final String DELETED = "DELETED";

    @Resource private ProjectOutsourcingCommandDedupMapper commandDedupMapper;
    @Resource private ProjectOutsourcingRequestHasher requestHasher;

    public ProjectOutsourcingCommandDedupDO beginDraftCommand(String requestId, String action,
            Long receiptId, String requestHash) {
        ProjectOutsourcingCommandDedupDO command = pending(requestId, action, receiptId, requestHash);
        try {
            insert(command);
            return command;
        } catch (DuplicateKeyException ex) {
            ProjectOutsourcingCommandDedupDO existing = existing(requestId, action);
            if (!BUSINESS_TYPE.equals(existing.getBusinessType())
                    || !Objects.equals(action, existing.getAction())
                    || !Objects.equals(requestHash, existing.getRequestHash())
                    || UPDATE_ACTION.equals(action) && !Objects.equals(receiptId, existing.getBusinessId())) {
                throw exception(OUTSOURCING_IDEMPOTENCY_CONFLICT);
            }
            validateCompletedResult(existing, existing.getBusinessId(), DRAFT);
            return existing;
        }
    }

    public ProjectOutsourcingCommandDedupDO beginActionCommand(String requestId, String action,
            Long receiptId, String requestHash, String expectedStatus) {
        ProjectOutsourcingCommandDedupDO command = pending(requestId, action, receiptId, requestHash);
        try {
            insert(command);
            return command;
        } catch (DuplicateKeyException ex) {
            ProjectOutsourcingCommandDedupDO existing = existing(requestId, action);
            if (!BUSINESS_TYPE.equals(existing.getBusinessType())
                    || !Objects.equals(action, existing.getAction())
                    || !Objects.equals(receiptId, existing.getBusinessId())
                    || !Objects.equals(requestHash, existing.getRequestHash())) {
                throw exception(OUTSOURCING_IDEMPOTENCY_CONFLICT);
            }
            validateCompletedResult(existing, receiptId, expectedStatus);
            return existing;
        }
    }

    public ProjectOutsourcingCommandDedupDO beginDeleteCommand(String requestId, Long receiptId,
            String requestHash) {
        return beginActionCommand(requestId, DELETE_ACTION, receiptId, requestHash, DELETED);
    }

    public boolean isCompleted(ProjectOutsourcingCommandDedupDO command) {
        return ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus().equals(command.getStatus());
    }

    public void completeDraftCommand(ProjectOutsourcingCommandDedupDO command, Long receiptId) {
        completeCommand(command, receiptId, DRAFT);
        command.setBusinessId(receiptId);
    }

    public void completeCommand(ProjectOutsourcingCommandDedupDO command, Long receiptId, String status) {
        Map<String, Object> result = result(receiptId, status);
        requireSingleRow(commandDedupMapper.updatePendingToSucceeded(
                command.getId(), receiptId, receiptId, result));
        command.setStatus(ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus());
        command.setResultId(receiptId);
        command.setResultJson(result);
    }

    public String hashCreate(ProjectOutsourcingReceiptCreateDTO request, Long operatorUserId) {
        Map<String, Object> payload = baseHash("CREATE_RECEIPT", request.getRequestId(), operatorUserId);
        payload.put("receiptNo", request.getReceiptNo());
        payload.put("orderId", request.getOrderId());
        payload.put("remark", request.getRemark());
        payload.put("items", hashItems(request.getItems()));
        return requestHasher.hash(payload);
    }

    public String hashUpdate(ProjectOutsourcingReceiptUpdateDTO request, Long operatorUserId) {
        Map<String, Object> payload = baseHash(UPDATE_ACTION, request.getRequestId(), operatorUserId);
        payload.put("receiptId", request.getId());
        payload.put("remark", request.getRemark());
        payload.put("items", hashItems(request.getItems()));
        return requestHasher.hash(payload);
    }

    public String hashAction(Long receiptId, String reason, Long operatorUserId, String action) {
        Map<String, Object> payload = baseHash(action, null, operatorUserId);
        payload.put("receiptId", receiptId);
        payload.put("reason", reason);
        return requestHasher.hash(payload);
    }

    private Map<String, Object> baseHash(String action, String requestId, Long operatorUserId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("action", action);
        payload.put("operatorUserId", operatorUserId);
        if (requestId != null) {
            payload.put("requestId", requestId);
        }
        return payload;
    }

    private List<Map<String, Object>> hashItems(List<ProjectOutsourcingReceiptItemDTO> items) {
        List<Map<String, Object>> payload = new ArrayList<>();
        for (ProjectOutsourcingReceiptItemDTO item : items) {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("orderItemId", item.getOrderItemId());
            value.put("itemType", item.getItemType());
            value.put("quantity", item.getQuantity());
            value.put("targetWarehouseCode", item.getTargetWarehouseCode());
            List<Map<String, Object>> consumptions = new ArrayList<>();
            if (item.getConsumptions() != null) {
                for (ProjectOutsourcingConsumptionDTO consumption : item.getConsumptions()) {
                    Map<String, Object> mapped = new LinkedHashMap<>();
                    mapped.put("issueItemId", consumption.getIssueItemId());
                    if (consumption.getOrderItemId() != null) {
                        mapped.put("orderItemId", consumption.getOrderItemId());
                    }
                    mapped.put("quantity", consumption.getQuantity());
                    consumptions.add(mapped);
                }
            }
            value.put("consumptions", consumptions);
            payload.add(value);
        }
        return payload;
    }

    private ProjectOutsourcingCommandDedupDO pending(String requestId, String action,
            Long receiptId, String requestHash) {
        ProjectOutsourcingCommandDedupDO command = ProjectOutsourcingCommandDedupDO.builder()
                .requestId(requestId).action(action).businessType(BUSINESS_TYPE).businessId(receiptId)
                .requestHash(requestHash).status(ProjectOutsourcingDedupStatusEnum.PENDING.getStatus()).build();
        command.setTenantId(TenantContextHolder.getRequiredTenantId());
        return command;
    }

    private void insert(ProjectOutsourcingCommandDedupDO command) {
        requireSingleRow(commandDedupMapper.insert(command));
        if (command.getId() == null) {
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
        }
    }

    private ProjectOutsourcingCommandDedupDO existing(String requestId, String action) {
        ProjectOutsourcingCommandDedupDO existing =
                commandDedupMapper.selectByRequestIdAndActionForUpdate(requestId, action);
        if (existing == null) {
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
        }
        return existing;
    }

    private void validateCompletedResult(ProjectOutsourcingCommandDedupDO command, Long receiptId,
            String expectedStatus) {
        if (!isCompleted(command)) {
            throw exception(OUTSOURCING_IDEMPOTENCY_IN_PROGRESS);
        }
        Map<String, Object> result = command.getResultJson();
        if (receiptId == null || !Objects.equals(receiptId, command.getResultId()) || result == null
                || !matchesLong(result.get("receiptId"), receiptId)
                || !Objects.equals(expectedStatus, result.get("status"))) {
            throw exception(OUTSOURCING_IDEMPOTENCY_CONFLICT);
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

    private Map<String, Object> result(Long receiptId, String status) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("receiptId", receiptId);
        result.put("status", status);
        return result;
    }

    private void requireSingleRow(int affectedRows) {
        if (affectedRows != 1) {
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
        }
    }

}
