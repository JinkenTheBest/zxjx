package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingCommandDedupDO;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingCommandDedupMapper;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingDedupStatusEnum;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationLossDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationUpdateDTO;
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
public class ProjectOutsourcingReconciliationDedupCoordinator {

    static final String BUSINESS_TYPE = "OUTSOURCING_RECONCILIATION";

    @Resource private ProjectOutsourcingCommandDedupMapper commandDedupMapper;
    @Resource private ProjectOutsourcingRequestHasher requestHasher;

    public ProjectOutsourcingCommandDedupDO beginCreate(ProjectOutsourcingReconciliationCreateDTO request,
                                                         Long operatorUserId) {
        Map<String, Object> value = draftHash("CREATE_RECONCILIATION", request.getRemark(),
                request.getLosses(), request.getAdjustmentAmount(), request.getAdjustmentReason(), operatorUserId);
        value.put("reconciliationNo", request.getReconciliationNo());
        value.put("orderId", request.getOrderId());
        if (request.getFinalPayableAmount() != null) {
            value.put("finalPayableAmount", request.getFinalPayableAmount());
        }
        putFinalTaxRate(value, request.getFinalTaxRate());
        return begin(request.getRequestId(), "CREATE_RECONCILIATION", null,
                requestHasher.hash(value), "DRAFT");
    }

    public ProjectOutsourcingCommandDedupDO beginUpdate(ProjectOutsourcingReconciliationUpdateDTO request,
                                                         Long operatorUserId) {
        Map<String, Object> value = draftHash("UPDATE_RECONCILIATION", request.getRemark(),
                request.getLosses(), request.getAdjustmentAmount(), request.getAdjustmentReason(), operatorUserId);
        value.put("reconciliationId", request.getId());
        if (request.getFinalPayableAmount() != null) {
            value.put("finalPayableAmount", request.getFinalPayableAmount());
        }
        putFinalTaxRate(value, request.getFinalTaxRate());
        return begin(request.getRequestId(), "UPDATE_RECONCILIATION", request.getId(),
                requestHasher.hash(value), "DRAFT");
    }

    public ProjectOutsourcingCommandDedupDO beginAction(Long reconciliationId,
            ProjectOutsourcingActionDTO action, Long operatorUserId, String actionName, String expectedStatus) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("action", actionName);
        value.put("reconciliationId", reconciliationId);
        value.put("reason", action.getReason());
        value.put("operatorUserId", operatorUserId);
        return begin(action.getRequestId(), actionName, reconciliationId,
                requestHasher.hash(value), expectedStatus);
    }

    public boolean isCompleted(ProjectOutsourcingCommandDedupDO command) {
        return ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus().equals(command.getStatus());
    }

    public void complete(ProjectOutsourcingCommandDedupDO command, Long reconciliationId, String status) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("reconciliationId", reconciliationId);
        result.put("status", status);
        complete(command, reconciliationId, result);
    }

    public void completeSettlement(ProjectOutsourcingCommandDedupDO command,
            ProjectOutsourcingReconciliationDO document, String status) {
        if (document.getFinalPayableAmount() == null) {
            complete(command, document.getId(), status);
            return;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("reconciliationId", document.getId());
        result.put("status", status);
        result.put("finalPayableAmount", document.getFinalPayableAmount().toPlainString());
        result.put("finalTaxRate", document.getFinalTaxRate() == null ? "0" : document.getFinalTaxRate().toPlainString());
        result.put("finalNetPayableAmount",
                document.getFinalNetPayableAmount() == null ? null : document.getFinalNetPayableAmount().toPlainString());
        result.put("effectivePayableAmount", document.getEffectivePayableAmount().toPlainString());
        complete(command, document.getId(), result);
    }

    private void complete(ProjectOutsourcingCommandDedupDO command, Long reconciliationId, Map<String, Object> result) {
        if (commandDedupMapper.updatePendingToSucceeded(
                command.getId(), reconciliationId, reconciliationId, result) != 1) {
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
        }
    }

    private ProjectOutsourcingCommandDedupDO begin(String requestId, String action, Long businessId,
                                                    String requestHash, String expectedStatus) {
        ProjectOutsourcingCommandDedupDO command = ProjectOutsourcingCommandDedupDO.builder()
                .requestId(requestId).action(action).businessType(BUSINESS_TYPE).businessId(businessId)
                .requestHash(requestHash).status(ProjectOutsourcingDedupStatusEnum.PENDING.getStatus()).build();
        command.setTenantId(TenantContextHolder.getRequiredTenantId());
        try {
            if (commandDedupMapper.insert(command) != 1 || command.getId() == null) {
                throw exception(OUTSOURCING_PERSISTENCE_FAILED);
            }
            return command;
        } catch (DuplicateKeyException duplicate) {
            ProjectOutsourcingCommandDedupDO existing =
                    commandDedupMapper.selectByRequestIdAndActionForUpdate(requestId, action);
            validateExisting(existing, businessId, requestHash, expectedStatus);
            return existing;
        }
    }

    private void validateExisting(ProjectOutsourcingCommandDedupDO command, Long businessId,
                                  String requestHash, String expectedStatus) {
        if (command == null || !BUSINESS_TYPE.equals(command.getBusinessType())
                || businessId != null && !Objects.equals(businessId, command.getBusinessId())
                || !Objects.equals(requestHash, command.getRequestHash())) {
            throw exception(OUTSOURCING_IDEMPOTENCY_CONFLICT);
        }
        if (!ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus().equals(command.getStatus())) {
            throw exception(OUTSOURCING_IDEMPOTENCY_IN_PROGRESS);
        }
        if (command.getBusinessId() == null || command.getResultId() == null || command.getResultJson() == null
                || !Objects.equals(command.getBusinessId(), command.getResultId())
                || !matchesId(command.getResultJson().get("reconciliationId"), command.getResultId())
                || !Objects.equals(expectedStatus, command.getResultJson().get("status"))) {
            throw exception(OUTSOURCING_IDEMPOTENCY_CONFLICT);
        }
        if (businessId != null && !Objects.equals(businessId, command.getResultId())) {
            throw exception(OUTSOURCING_IDEMPOTENCY_CONFLICT);
        }
    }

    private boolean matchesId(Object value, Long expected) {
        if (!(value instanceof Number) || expected == null) {
            return false;
        }
        try {
            return new BigDecimal(value.toString()).compareTo(BigDecimal.valueOf(expected)) == 0;
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private void putFinalTaxRate(Map<String, Object> value, BigDecimal rate) {
        if (rate != null) {
            value.put("finalTaxRate", rate.stripTrailingZeros().toPlainString());
        }
    }

    private Map<String, Object> draftHash(String action, String remark,
            List<ProjectOutsourcingReconciliationLossDTO> losses, BigDecimal adjustment,
            String adjustmentReason, Long operatorUserId) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("action", action);
        value.put("operatorUserId", operatorUserId);
        value.put("remark", remark);
        List<Map<String, Object>> orderedLosses = new ArrayList<>();
        for (ProjectOutsourcingReconciliationLossDTO loss : losses) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("orderItemId", loss.getOrderItemId());
            row.put("quantity", loss.getQuantity());
            row.put("responsibility", loss.getResponsibility());
            row.put("reason", loss.getReason());
            orderedLosses.add(row);
        }
        value.put("losses", orderedLosses);
        value.put("adjustmentAmount", adjustment);
        value.put("adjustmentReason", adjustmentReason);
        return value;
    }

}
