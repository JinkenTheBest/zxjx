package cn.iocoder.yudao.module.project.service.outsourcing.policy;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingOrderItemRoleEnum;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingOrderTypeEnum;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingSettlementBasisEnum;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingOrderItemDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingOrderSaveDTO;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_ITEM_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_STATUS_INVALID;

@Component
public class ProjectOutsourcingOrderPolicy {

    private static final BigDecimal FIXED_QUANTITY = new BigDecimal("1.0000");
    private static final int REASON_MAX_CODE_POINTS = 500;
    private static final int REQUEST_ID_MAX_CODE_POINTS = 100;

    public void validateAndNormalizeSave(ProjectOutsourcingOrderSaveDTO request, Long operatorUserId,
                                         boolean update) {
        if (operatorUserId == null || request == null || update && request.getId() == null) {
            throw exception(OUTSOURCING_ORDER_STATUS_INVALID);
        }
        request.setOrderNo(requireText(request.getOrderNo(), 64, OUTSOURCING_ORDER_STATUS_INVALID));
        request.setOrderType(trimUnicode(request.getOrderType()));
        request.setRemark(optionalText(request.getRemark(), 500));
        if (request.getProjectId() == null || request.getPlanApprovalId() == null || request.getVendorId() == null
                || !ProjectOutsourcingOrderTypeEnum.isValid(request.getOrderType())
                || request.getPlannedStartDate() != null && request.getPlannedEndDate() != null
                && request.getPlannedStartDate().isAfter(request.getPlannedEndDate())) {
            throw exception(OUTSOURCING_ORDER_STATUS_INVALID);
        }
        validateAndNormalizeItems(request);
    }

    public String validateAndNormalizeAction(Long orderId, ProjectOutsourcingActionDTO action,
                                             Long operatorUserId, boolean requestIdRequired) {
        if (orderId == null || action == null || operatorUserId == null) {
            throw exception(OUTSOURCING_ORDER_STATUS_INVALID);
        }
        String reason = trimUnicode(action.getReason());
        if (reason == null || reason.isEmpty()
                || reason.codePointCount(0, reason.length()) > REASON_MAX_CODE_POINTS) {
            throw exception(OUTSOURCING_ORDER_STATUS_INVALID);
        }
        String requestId = trimUnicode(action.getRequestId());
        if (requestIdRequired && (requestId == null || requestId.isEmpty()
                || requestId.codePointCount(0, requestId.length()) > REQUEST_ID_MAX_CODE_POINTS)) {
            throw exception(OUTSOURCING_ORDER_STATUS_INVALID);
        }
        action.setRequestId(requestId);
        action.setReason(reason);
        return reason;
    }

    public void validateReleasableAggregate(ProjectOutsourcingOrderDO order,
                                            List<ProjectOutsourcingOrderItemDO> items) {
        if (items == null || items.isEmpty()) {
            throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
        }
        int inputs = 0;
        int outputs = 0;
        Map<Long, ProjectOutsourcingOrderItemDO> byId = new HashMap<>();
        for (ProjectOutsourcingOrderItemDO item : items) {
            if (item.getId() == null || item.getMaterialId() == null || !validQuantity(item.getPlannedQuantity())
                    || !ProjectOutsourcingOrderItemRoleEnum.isValid(item.getItemRole())
                    || !ProjectOutsourcingSettlementBasisEnum.isValid(item.getSettlementBasis())
                    || byId.put(item.getId(), item) != null) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
            if (ProjectOutsourcingOrderItemRoleEnum.INPUT.getRole().equals(item.getItemRole())) {
                inputs++;
            } else {
                outputs++;
            }
        }
        if (inputs == 0 || outputs == 0) {
            throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
        }
        if (ProjectOutsourcingOrderTypeEnum.REPAIR.getType().equals(order.getOrderType())) {
            validatePersistedRepair(items, byId, inputs);
        } else {
            for (ProjectOutsourcingOrderItemDO item : items) {
                if (item.getReturnOfItemId() != null
                        || ProjectOutsourcingSettlementBasisEnum.REPAIRED_RETURN.getBasis()
                        .equals(item.getSettlementBasis())) {
                    throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
                }
            }
        }
    }

    public void freezeReleaseFacts(ProjectOutsourcingOrderDO order, List<ProjectOutsourcingOrderItemDO> items,
                                   Map<Long, ProjectMaterialDO> materials) {
        Map<Long, ProjectOutsourcingOrderItemDO> repairedOutputs = new HashMap<>();
        for (ProjectOutsourcingOrderItemDO item : items) {
            if (item.getReturnOfItemId() != null) {
                repairedOutputs.put(item.getReturnOfItemId(), item);
            }
        }
        items.sort(Comparator.comparing(ProjectOutsourcingOrderItemDO::getId));
        for (ProjectOutsourcingOrderItemDO item : items) {
            ProjectMaterialDO material = materials.get(item.getMaterialId());
            item.setMaterialCodeSnapshot(material.getMaterialCode());
            item.setMaterialNameSnapshot(material.getMaterialName());
            item.setSpecModelSnapshot(material.getSpecModel());
            item.setUnitSnapshot(material.getUnit());
            if (ProjectOutsourcingSettlementBasisEnum.FIXED.getBasis().equals(item.getSettlementBasis())) {
                item.setSettlementQuantity(FIXED_QUANTITY);
            } else if (ProjectOutsourcingSettlementBasisEnum.PROCESSED_OUTPUT.getBasis()
                    .equals(item.getSettlementBasis())) {
                if (!ProjectOutsourcingOrderItemRoleEnum.OUTPUT.getRole().equals(item.getItemRole())) {
                    throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
                }
                item.setSettlementQuantity(item.getPlannedQuantity());
            } else {
                ProjectOutsourcingOrderItemDO output = repairedOutputs.get(item.getId());
                if (!ProjectOutsourcingOrderTypeEnum.REPAIR.getType().equals(order.getOrderType())
                        || output == null) {
                    throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
                }
                item.setSettlementQuantity(output.getPlannedQuantity());
            }
        }
    }

    private void validateAndNormalizeItems(ProjectOutsourcingOrderSaveDTO request) {
        List<ProjectOutsourcingOrderItemDTO> items = request.getItems();
        if (items == null || items.isEmpty()) {
            throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
        }
        Map<Long, ProjectOutsourcingOrderItemDTO> inputsByAlias = new HashMap<>();
        int inputCount = 0;
        int outputCount = 0;
        for (ProjectOutsourcingOrderItemDTO item : items) {
            if (item == null) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
            item.setItemRole(trimUnicode(item.getItemRole()));
            item.setSettlementBasis(trimUnicode(item.getSettlementBasis()));
            if (!ProjectOutsourcingOrderItemRoleEnum.isValid(item.getItemRole())
                    || !ProjectOutsourcingSettlementBasisEnum.isValid(item.getSettlementBasis())
                    || item.getMaterialId() == null || !validQuantity(item.getPlannedQuantity())
                    || !validMoney(item.getTaxIncludedUnitPrice()) || !validTaxRate(item.getTaxRate())) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
            if (isInput(item)) {
                inputCount++;
                if (item.getId() != null && inputsByAlias.put(item.getId(), item) != null) {
                    throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
                }
            } else {
                outputCount++;
            }
        }
        if (inputCount == 0 || outputCount == 0) {
            throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
        }
        if (ProjectOutsourcingOrderTypeEnum.REPAIR.getType().equals(request.getOrderType())) {
            validateRepairPairing(items, inputsByAlias, inputCount);
        } else {
            for (ProjectOutsourcingOrderItemDTO item : items) {
                if (item.getReturnOfItemId() != null
                        || ProjectOutsourcingSettlementBasisEnum.REPAIRED_RETURN.getBasis()
                        .equals(item.getSettlementBasis())) {
                    throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
                }
            }
        }
    }

    private void validateRepairPairing(List<ProjectOutsourcingOrderItemDTO> items,
                                       Map<Long, ProjectOutsourcingOrderItemDTO> inputsByAlias,
                                       int inputCount) {
        Set<Long> pairedInputs = new HashSet<>();
        for (ProjectOutsourcingOrderItemDTO item : items) {
            if (isInput(item)) {
                if (item.getId() == null || item.getReturnOfItemId() != null
                        || !ProjectOutsourcingSettlementBasisEnum.REPAIRED_RETURN.getBasis()
                        .equals(item.getSettlementBasis())) {
                    throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
                }
                continue;
            }
            ProjectOutsourcingOrderItemDTO input = inputsByAlias.get(item.getReturnOfItemId());
            if (input == null || !pairedInputs.add(item.getReturnOfItemId())
                    || !Objects.equals(input.getMaterialId(), item.getMaterialId())
                    || input.getPlannedQuantity().compareTo(item.getPlannedQuantity()) != 0
                    || ProjectOutsourcingSettlementBasisEnum.REPAIRED_RETURN.getBasis()
                    .equals(item.getSettlementBasis())) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
        }
        if (pairedInputs.size() != inputCount) {
            throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
        }
    }

    private void validatePersistedRepair(List<ProjectOutsourcingOrderItemDO> items,
                                         Map<Long, ProjectOutsourcingOrderItemDO> byId, int inputCount) {
        Set<Long> paired = new HashSet<>();
        for (ProjectOutsourcingOrderItemDO item : items) {
            if (ProjectOutsourcingOrderItemRoleEnum.INPUT.getRole().equals(item.getItemRole())) {
                if (item.getReturnOfItemId() != null
                        || !ProjectOutsourcingSettlementBasisEnum.REPAIRED_RETURN.getBasis()
                        .equals(item.getSettlementBasis())) {
                    throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
                }
                continue;
            }
            ProjectOutsourcingOrderItemDO input = byId.get(item.getReturnOfItemId());
            if (input == null || !ProjectOutsourcingOrderItemRoleEnum.INPUT.getRole().equals(input.getItemRole())
                    || !paired.add(input.getId()) || !Objects.equals(input.getMaterialId(), item.getMaterialId())
                    || input.getPlannedQuantity().compareTo(item.getPlannedQuantity()) != 0) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
        }
        if (paired.size() != inputCount) {
            throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
        }
    }

    private boolean validQuantity(BigDecimal value) {
        return value != null && value.signum() > 0 && value.scale() <= 4;
    }

    private boolean validMoney(BigDecimal value) {
        return value != null && value.signum() >= 0 && value.scale() <= 2;
    }

    private boolean validTaxRate(BigDecimal value) {
        return value != null && value.signum() >= 0 && value.compareTo(new BigDecimal("100")) <= 0
                && value.scale() <= 4;
    }

    private boolean isInput(ProjectOutsourcingOrderItemDTO item) {
        return ProjectOutsourcingOrderItemRoleEnum.INPUT.getRole().equals(item.getItemRole());
    }

    private String requireText(String value, int maxCodePoints, ErrorCode errorCode) {
        String normalized = trimUnicode(value);
        if (normalized == null || normalized.isEmpty()
                || normalized.codePointCount(0, normalized.length()) > maxCodePoints) {
            throw exception(errorCode);
        }
        return normalized;
    }

    private String optionalText(String value, int maxCodePoints) {
        String normalized = trimUnicode(value);
        if (normalized != null && normalized.codePointCount(0, normalized.length()) > maxCodePoints) {
            throw exception(OUTSOURCING_ORDER_STATUS_INVALID);
        }
        return normalized;
    }

    private String trimUnicode(String value) {
        if (value == null) {
            return null;
        }
        int start = 0;
        int end = value.length();
        while (start < end) {
            int codePoint = value.codePointAt(start);
            if (!Character.isWhitespace(codePoint) && !Character.isSpaceChar(codePoint)) {
                break;
            }
            start += Character.charCount(codePoint);
        }
        while (start < end) {
            int codePoint = value.codePointBefore(end);
            if (!Character.isWhitespace(codePoint) && !Character.isSpaceChar(codePoint)) {
                break;
            }
            end -= Character.charCount(codePoint);
        }
        return value.substring(start, end);
    }

}
